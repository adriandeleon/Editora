---
title: "Threads, history & memory"
description: "Debug History, the Threads view, thread dumps, Parallel Stacks, disassembly and memory, loaded sources and code without a file."
category: Run & debug
order: 6
---

Part of [Debugging](/docs/debugging), which starts a session, describes the Debug window and lists every debugger command.

These views show a session from other sides: its earlier stops, every thread
at once, and the code and memory under the source.

## Debug History

The Debug window keeps each stop of a session as it was shown: the call stack,
the values you looked at in Variables, your watches, the inline values and the
pinned values. After the program has run on, you can go back to an earlier
stop and read them again. Editora keeps the stops itself and asks the debugger
for nothing, so this works with every language's debugger.

- **Back** and **Forward**, the ‹ and › buttons in the Debug window's toolbar
  (or **Debug: Back** and **Debug: Forward**), go to the stop before or after
  the one shown.
- **Debug: Show History…** (`debug.showHistory`) lists the stops, each with
  its number, time, why it stopped and where. Pick one to go back to it.

![The Debug History list: Stop 7, breakpoint, main.checkout — shelf.go:46, then Stops 6 to 1, each a breakpoint in main.checkout at shelf.go:42, with the time of each stop](/screenshots/docs/debug-history-list.png "Debug: Show History… lists the stops of the session, newest first.")

An earlier stop is shown read-only. A banner above the Debug window says which
stop it is, when and where it stopped, and that the values are as they were
then; its **Back to the live stop** button returns to the program as it is now.
The stop's call stack and values fill the Debug window, values that changed
since the stop before are [highlighted](/docs/debugging-values#inspecting-values) as usual, and the
editor marks the stop's line grey, with its inline and pinned values. Hovering
a name evaluates nothing there. Forward from the last stop, a step, Continue or
a new stop also return to the live stop.

![shelf.go during a Go debug session, shown at stop 4 of 7: line 42, total += subtotal, is marked grey with its inline values, total: 19.919 and subtotal: 4.8; the Debug window below has the banner Stop 4 at 22:33:59, breakpoint: main.checkout (shelf.go:42). Values as they were then; the program has run on, with a Back to the live stop link, the call stack at main.checkout, Variables with the values that changed since stop 3 highlighted, and the console listing Recorded stop 1 to Recorded stop 6](/screenshots/docs/debug-history.png "An earlier stop, read back from Debug History: a recording breakpoint kept six stops while the program ran on.")

Only values that were fetched while the stop was live are kept. A row nobody
unfolded at that stop reads *(not opened at that stop)*, since its children
were never asked for and the program has moved on.

**Show Value History**, in the right-click menu of a Variables or Watches row
(`debug.selectedValueHistory`), lists that row's value at every kept stop of the same frame and marks the ones
that changed. Pick one to go back to that stop. At an earlier stop, the menu
also has Copy Value and Copy Name, since nothing there can be changed.

The stops are kept in memory only, never on disk. A session keeps 200 by
default and forgets the oldest past that; **Stops kept** under **Settings →
Debugging → History** sets it to Off, 50, 200, 1,000 or 5,000. A new session
starts an empty history, but after the program ends you can still read the
last session's stops until you start the next one.
[Recording breakpoints](/docs/debugging-breakpoints#recording-breakpoints) add stops to the history
without stopping the program.

## Threads view

The call stack shows one thread at a time, the one picked in the thread
dropdown above it (**Debug: Choose Thread…**, `debug.chooseThread`, opens it
from the keyboard). The **Threads** switch beside that dropdown
(`debug.toggleThreadsView`) replaces the frames and the dropdown with every
thread of the program. **Debug: Threads**
(`debug.threads`, also in **Run ▸ Debugger**) opens the Debug window on it.
Turn the switch off to see the frames again.

Each row names a thread and its state: **Running**, or suspended and why:

- **Suspended at a breakpoint**
- **Suspended after a step**
- **Suspended on an exception**
- **Paused**
- **Suspended at its start**
- **Suspended on entering a method**
- **Suspended on a field access**

The thread on screen, whose frames and variables the Debug window shows, is in
bold and marked ▶. The JVM's own housekeeping threads are left out, unless one
of them is suspended.

Right-click a thread to act on it alone:

- **Pause Thread** (`debug.pauseSelectedThread`), on a running thread, suspends that thread alone; the others
  keep running. Its stop is shown, as any stop is.
- **Resume Thread** (`debug.resumeSelectedThread`), on a suspended thread, resumes that thread alone; the
  others stay suspended. If it was the thread on screen, the next suspended
  thread is shown.
- **Show Frames** (`debug.showSelectedThreadFrames`), on a suspended thread, turns the switch off and shows that
  thread's call stack and variables. Enter or a double-click on the row does the
  same.
- **Terminate Thread** (`debug.terminateSelectedThread`) ends that thread alone, after a question that names it,
  since it can't be undone; the program goes on without it. It is there only with a debugger that can end one
  thread, such as CodeLLDB, netcoredbg, or the JavaScript debugger for a worker. GDB can't.

The list follows each stop and Continue, and threads that start or end while
the program runs update it.

With Python (debugpy), Pause Thread and Resume Thread pause or resume the whole
program, not one thread.

## Thread Dump

**Debug: Thread Dump** (`debug.threadDump`, also in **Run ▸ Debugger** and the
right-click menus of the [Threads view](#threads-view) and the call stack)
shows every thread of the program with its call stack, in a window of its own,
as IntelliJ IDEA's Get Thread Dump does. The threads are listed on the left
with their state, the thread on screen first; the selected one's call stack is
on the right.

It works on a running program too: Editora pauses it for a moment, takes the
dump and lets it go on, without moving the editor to where it was. That is the
way to see what a program that hangs is doing. On a paused program, the dump is
of the stop.

- **Merge identical stacks**, on by default, puts threads whose stacks are the
  same in one row, such as *worker-0 and 19 others*, so twenty pool workers
  waiting in one place read as one.
- The **Filter threads and frames** field finds a thread by its name or by a
  frame's text.
- Enter or a double-click on a frame opens its code at its line, even after the
  program went on: the dump is a snapshot.
- **Copy** (`debug.copyDump`) puts the dump on the clipboard as text, laid
  out as `jstack` prints one; **Open as Text** (`debug.openDumpAsText`) opens
  it in a read-only tab; **Take Again** takes a new one.

A thread that was running when the dump was taken has no call stack, and the
window says so and suggests Pause, then Take Again. That happens with Java when
a breakpoint stops only its own thread (see
[Threads in a Java program](/docs/java#threads-in-a-java-program)). Thread Dump works
with Java, Python, Go and every other debugger that lists threads; Go's
goroutines are listed as threads.

## Parallel Stacks

**Debug: Parallel Stacks** (`debug.parallelStacks`, beside Thread Dump in
**Run ▸ Debugger** and the Threads view's and call stack's menus) draws every
thread's call stack as one tree, as Visual Studio's Parallel Stacks window
does. The outermost calls are at the bottom. Threads that went through the same
calls share a box, which names how many threads it holds, and the tree branches
where they went different ways, so twenty workers waiting in one place are one
box of twenty threads. A frame whose threads are on different lines of the same
function says *several lines*.

The thread on screen is highlighted all the way up, through each box it passes
and its own top frame. A click on a frame, or Enter on it, opens its line.
**Copy** (`debug.copyDump` too) puts the tree on the clipboard as indented
text, and **Take Again** draws it anew. As with Thread Dump, a running program is paused for a moment
and goes on, and threads that were running at a stop, with no stack to draw,
are counted in a note. Checked with Python, Java and Go.

## Disassembly and Memory

For C, C++, Rust and Go, the Debug window's third area shows the machine code
and the memory of the program as well as its console, as VS Code, Visual
Studio and IntelliJ do. Three toggles in the area's header switch between
**Console** (`debug.showConsoleArea`), **Disassembly** and **Memory**. **Debug: Show Disassembly**
(`debug.showDisassembly`) and **Debug: Show Memory** (`debug.showMemory`), also
in **Run ▸ Debugger**, open the Debug window on them. Both views need a
debugger that offers them: CodeLLDB, which debugs Rust, C and C++, GDB, which
debugs C and C++, and Delve, which debugs Go, do. With another debugger, the view says it can't.

**Disassembly** shows the machine instructions around the selected frame,
about 120 of them, with their addresses. The instruction the frame is at is
marked and selected, and each run of instructions is labelled with the source
line it came from. Double-click an instruction to open its source line. The
list is filled again at each stop and when you pick another frame in the call
stack.

![shelf.go paused on line 39 in a Go program, with the Debug window's Disassembly view open beside Variables: machine instructions such as CALL main.discountFor(SB) and MOVSD_XMM X0, 0x58(SP) with their addresses, runs labelled shelf.go:37, shelf.go:38 and shelf.go:39, and the instruction the frame is at highlighted](/screenshots/docs/debug-disassembly.png "The Disassembly view: the instructions around the stopped line, each run labelled with its source line.")

While the Disassembly list has the keyboard, **Step Over** and **Step Into**
step one instruction at a time instead of one line, as in VS Code's
Disassembly view. **Debug: Step Over Instruction**
(`debug.stepOverInstruction`) and **Debug: Step Into Instruction**
(`debug.stepIntoInstruction`), in **Run ▸ Stepping**, do it from anywhere; Step
Into Instruction follows a call into the called function. With a debugger that
steps only by line, they say so in the status bar.

**Memory** shows the program's memory as rows of 16 bytes: the address, the
bytes in hexadecimal, and the same bytes as text. It reads 256 bytes at a time;
the ◀ and ▶ buttons (`debug.memoryPreviousPage`, `debug.memoryNextPage`) show
the 256 bytes before or after. Type an address
(`0x…`) or an expression, such as a variable's name, in its field and press
Enter: an expression shows the memory where its value is. **View Memory**
(`debug.viewSelectedMemory`), in a variable's right-click menu in Variables,
opens the view at that variable.
Memory that can't be read, or an expression with no address, is said in the
view.

To change memory while the program is paused, double-click a row of the
Memory view, press F2, or choose **Edit Bytes…** in its right-click menu, and
type the new bytes, in hexadecimal or as "quoted text". Only the bytes you
changed are written, and the Memory view and Variables show the new values.
This works on CodeLLDB, GDB and Delve.

When the debugger says that memory changed, for example after you set a
variable's value, the Memory view reads its page again if the change falls on
it.

### Data breakpoints on an address

**Debug: Add Data Breakpoint at Address…** (`debug.addDataBreakpointAtAddress`),
also in a Memory view row's right-click menu, stops the program when bytes at
an address are written, like Visual Studio's New Data Breakpoint. It asks for
the address (from the selected row's first byte, or typed as `0x…`) and how many
bytes to watch, 4 at first. The Breakpoints list shows each one: Enter opens the
Memory view at it, and Alt+D removes it. An address belongs to one run of the
program, and moves from run to run, so these last for the debug session and are
not saved. They need a debugger that watches memory by address (DAP's
`supportsDataBreakpointBytes`), such as CodeLLDB; GDB's debug adapter doesn't
offer data breakpoints, so the command says so there.

### Instruction breakpoints

In the Disassembly view, click the margin before an instruction's address,
press F9, or use the row's right-click menu to put a breakpoint on that one
machine instruction. The program stops there, and the Disassembly view opens
at it. **Edit Breakpoint…** on the row gives it a condition and a hit count,
as a line breakpoint has. The Breakpoints list shows the session's
instruction breakpoints too: Enter opens the Disassembly view at one, and
Alt+D removes it. An address belongs to one run of the program, so instruction
breakpoints last for the debug session. They work on CodeLLDB, GDB and Delve.

## Loaded Sources and Modules

While a session runs, two lists show what the program has loaded. Both are in
**Run ▸ Debugger** and the palette, where they are greyed out when no session
runs.

**Debug: Loaded Sources…** (`debug.loadedSources`), like VS Code's Loaded
Scripts, lists the scripts and source files the program has loaded: your
project's files first, then other files, then code the debugger has only in
memory, such as Node.js's own modules (`<node_internals>/…`) and code run
through `eval`. Type to filter it. Enter on a file opens it in its tab, where
breakpoints work as anywhere. Enter on code in memory opens it read-only, with
the text the debugger gives, as [Code without a file](#code-without-a-file)
describes.

![The Debug: Loaded Sources… list over a paused JavaScript session: shelf.js marked project folder first, then \<node_internals\>/_http_agent, _http_client, async_hooks, buffer and others, each marked read-only, from the debugger · Skipped by skipFiles](/screenshots/docs/debug-loaded-sources.png "Loaded Sources in a Node.js session: the project's file first, then Node.js's own modules.")

**Debug: Modules…** (`debug.modules`), like Visual Studio's Modules window,
lists the libraries, assemblies or modules the program has loaded, your code
first. Each row shows what the debugger says of it: whether its symbols are
loaded, its version, whether it is your code or optimized, its address range,
and its path. Enter or Alt+C copies the module's path.

![The Debug: Modules… list over a C# session paused in Checkout.cs: Shelf.dll first with Symbols loaded. and its path in the project's bin/Debug/net10.0 folder, then System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll and System.Runtime.InteropServices.dll, each with Symbols not found. and its path in the .NET shared runtime](/screenshots/docs/debug-modules.png "Modules in a C# session: the program's own assembly first, with its symbols loaded, then the .NET assemblies it uses.")

Which list a debugger fills:

| Debugger | Loaded Sources | Modules |
| --- | --- | --- |
| JavaScript and TypeScript (vscode-js-debug) | yes | no |
| Rust, C and C++ (CodeLLDB) | no | yes, with symbol status |
| C# (netcoredbg) | no | yes |
| Python (debugpy) | no | the modules whose code has run under the debugger, such as your script as `__main__`; not every import |
| Java, Go | no | no |

When the debugger doesn't fill a list, as Java's and Go's fill neither, the
command says so in the status bar. The lists follow the program as
it runs: a source or module it unloads drops out.

## Code without a file

When a JavaScript or TypeScript program stops in, or steps into, code the
debugger holds only in memory, such as code run through `eval`, that code opens in a read-only tab, named as the debugger names it
(such as `<eval>/VM46947589`), with the current line marked, as VS Code shows
it. The tab opens once per
session; a later stop in the same code brings it to the front. The call stack
shows such frames like any other, and clicking one opens its code.

![A read-only tab named \<eval\>/VM46947589 holding the five lines of a report function, line 3 debugger; marked as the current line, and the Debug window with the call stack global.report:3, VM46947589 above \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Code run through eval, shown read-only where it stopped.")

Breakpoints can be set in that tab. They last for that debug session only:
they are not saved, and they go when the session ends, because the code exists
only in that run of the program.

A pause while the program waits inside Node.js's own code, in a timer for
example, still shows your own line, not Node.js's internals. Python's debugger
leaves code run through `exec` out of the call stack by default, so in practice
this is for JavaScript and TypeScript. An earlier stop in such code, seen in
[Debug History](#debug-history), still says there is no source.
