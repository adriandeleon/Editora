---
title: "Breakpoints"
description: "Line, conditional, logpoint, temporary, triggered, lambda, inline, method, field and exception breakpoints, and managing, grouping and sharing them."
category: Run & debug
order: 4
---

Part of [Debugging](/docs/debugging), which starts a session, describes the Debug window and lists every debugger command.

Breakpoints live in a leftmost gutter strip and are saved per project. Click
the strip to set or remove one; each kind below has its own command and glyph.

## Edit Breakpoint

**Edit Breakpoint** (`debug.editBreakpoint`, `C-c C-d e` in the Emacs keymap,
also in a breakpoint's right-click menu) is a form with a **condition**, a **hit count**, a **log
message** (which turns it into a [logpoint](#logpoints) that logs and never suspends), an
**Enabled** toggle, **Remove once hit**, which makes it a
[temporary breakpoint](#temporary-breakpoints), **Record and continue**,
which makes it a [recording breakpoint](#recording-breakpoints), **Wait for**,
which makes it a [triggered breakpoint](#triggered-breakpoints),
**Group**, which puts it in a [group](#breakpoint-groups), and three
[filters](#breakpoint-filters) that limit it to some threads, callers or one
object. Its title names the file and line, such as *Edit
Breakpoint — Main.java:27*, and the line's code is shown above the fields, since
the form can cover that line. The hit count makes it stop only on that hit: `5`
stops on the fifth. Python also takes forms such as `>= 3` or `% 2`; the other
debuggers take only a number, and the field's hint says which. A breakpoint
with a condition or a hit count is drawn as conditional. Breakpoints in closed
files are honored too.

![The Edit Breakpoint form for Shelf.java line 50 over the editor: the line's code above the fields, a Condition field with item.price() > 1.0 typed, an empty Log message, a Hit count field whose hint reads Every hit, or a number: 5 stops on the fifth hit, Enabled ticked, Remove once hit, and Cancel and OK buttons](/screenshots/docs/edit-breakpoint.png "Edit Breakpoint: a condition, a hit count, or a log message that turns it into a logpoint.")

## Moved and unverified breakpoints

The debugger may set a breakpoint on another line than the one you chose: in
Python, a breakpoint on a blank or comment line goes to a nearby line with code.
The breakpoint then moves to that line, and the status bar says so. If that line
already has a breakpoint, the moved one is removed and the one already there,
with its condition, is kept.

While a session runs, a breakpoint the debugger has **not verified** (its code
is not loaded yet, or the line has no code) is drawn as a hollow ring, with the
debugger's explanation on hover. Every breakpoint is hollow from the start of
the session until the debugger answers, and the markers return to normal when
the session ends.

## Managing breakpoints

A breakpoint's glyph shows its kind by shape as well as colour: a dot for a
plain breakpoint, a diamond for a logpoint, two "=" bars for a breakpoint with
a condition or a hit count, a "1" for a
[temporary breakpoint](#temporary-breakpoints), a λ for a
[lambda breakpoint](#lambda-breakpoints), purple with a ring for a
[recording breakpoint](#recording-breakpoints), an hourglass for a
[triggered breakpoint](#triggered-breakpoints), and grey for a disabled one. Java
[method breakpoints and field watchpoints](#method-breakpoints-and-field-watchpoints)
have marks of their own on their member's line.
Its hover names the condition, log message, hit count and group, and says when it is
disabled, removed once hit, recorded in Debug History, or waiting for another
breakpoint. A hit
count stops on that hit in Java too: `3` stops the third time the line runs.

Right-click a glyph for **Edit Breakpoint…**, **Enable Breakpoint** or
**Disable Breakpoint**, **Remove Breakpoint**, **Add Triggered Breakpoint…**,
**Move Breakpoint to Group…** and **Breakpoints…**; on a line that starts a
lambda or, in JavaScript and TypeScript, a function, the menu also has
**Stop on the Line** and **Stop in Lambda n** (see
[Lambda breakpoints](#lambda-breakpoints)). The editor's right-click menu has a
**Breakpoints** submenu with every breakpoint action for the line: Toggle
Breakpoint, Toggle Temporary Breakpoint, Toggle Recording Breakpoint, Toggle
Lambda Breakpoint on a line that starts a lambda, Add Logpoint, Add Triggered
Breakpoint, Edit Breakpoint, Move Breakpoint to Group, Enable / Disable
Breakpoint, then Breakpoints… and Mute Breakpoints. While the program is
paused, the editor's menu also has Run to Cursor,
[Force Run to Cursor](/docs/debugging-values#force-run-to-cursor), Show Value at Caret,
[Evaluate Expression](/docs/debugging-values#the-evaluate-window) and Add to Watches.

Click the gutter strip to toggle a breakpoint; Shift+click it to add a
[logpoint](#logpoints). A breakpoint can't be set on a blank line or on a line that holds only a
comment; the status bar says so. Removing one is always possible. A line with
only a closing `}` takes a breakpoint.

Removing a breakpoint that you set up asks nothing: one with a condition, a log
message, a hit count, a group or a filter, a method breakpoint or field
watchpoint with a condition, or an
[exception breakpoint by type](#exception-breakpoints-by-type). The status bar
says it was removed, and
[**Edit: Undo Last Removal**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, in the Edit menu; no key until you give it one) puts the
last one back as it was, with its condition, group and filters. It does the
same for a [watch](/docs/debugging-values#watches) and a [pinned value](/docs/debugging-values#pinned-values). When the breakpoint
can't go back where it was (the file was closed, the line reads something else,
or a new breakpoint is on it), it says so and changes nothing. A plain
breakpoint isn't recorded: a click sets it again.

**Debug: Breakpoints…** (`C-c C-d l`; Ctrl+Shift+F8 in the IntelliJ keymap,
⇧⌘F8 on macOS) lists every breakpoint. Each row has the gutter's glyph for its kind, its file,
line and code, and below them what it does (its condition or log message) and
its folder, relative to the project (none for a file at the project root), or with
your home folder shortened to `~`. With no breakpoints, the list says how to set
one. A breakpoint that waits for another says which, such as *Waits until
shelf.js:12 is hit*, and one in a [group](#breakpoint-groups) names it, such as
*Group: checkout*. Type to filter it, by file, code or group name; Enter jumps
to the selected breakpoint, Alt+E enables or disables it, Alt+D removes it,
Alt+G turns its whole group on or off, and Alt+M mutes them all. These keys are
the list's own in every keymap: in Emacs, Alt+G here does not start the `M-g`
go-to keys. Java
[method breakpoints and field watchpoints](#method-breakpoints-and-field-watchpoints)
are listed after the line breakpoints.

**Debug: Mute Breakpoints** (`C-c C-d m`) turns every breakpoint off without
removing it, until you run it again. It also stops exception breakpoints from
stopping the program; your caught and uncaught choices come back when you turn
it off. While breakpoints are muted, every glyph is faded, a glyph's hover says
that none of them stops the program, Mute Breakpoints is checked in
Run ▸ Breakpoints, and the Debug window's state line says "breakpoints muted".
Editora keeps the choice for each project, so a muted project is still muted
when you open it again. **Debug: Enable / Disable Breakpoint** (`C-c C-d t`)
switches the breakpoint on the caret line. These commands are in
**Run ▸ Breakpoints**.

## Logpoints

A logpoint logs a message each time its line runs, and the program goes on
without stopping, like a `print` you don't have to add to the code and remove
again. IntelliJ IDEA calls these non-suspending breakpoints with a log message,
and VS Code calls them logpoints.

To add one in a single step, **Shift+click** the breakpoint gutter on the line,
as in IntelliJ, or run **Debug: Add Logpoint…** (`debug.addLogpoint`;
`C-c C-d g` in the Emacs keymap) on the caret line. It is also in the editor's
right-click **Breakpoints** submenu and in **Run ▸ Breakpoints**. A small form,
*Add Logpoint* with the file and line in its title, asks only for the
**Log message**. Put an expression in braces to include its value:
`{item.name}: total = {total}`. While the program is paused, the field completes
the `{expression}` at the caret, as the full
[Edit Breakpoint](#edit-breakpoint) form does.

![The Add Logpoint — shelf.js:13 form over the editor: the line's code total += subtotal; above a Log message field holding {item.name}: total = {total}, a hint that it is logged each time the line runs and the program does not suspend, and Cancel and OK buttons](/screenshots/docs/debug-add-logpoint.png "Add Logpoint asks only for the message; braces include a value.")

OK makes the line a logpoint, drawn as a blue diamond, and the status bar says
it logs and never suspends. OK is greyed out while the message is blank, so the
form never leaves a breakpoint that stops the program; Cancel adds nothing.
On a line that already has a breakpoint, the form opens with its current
message, and OK changes only the message: its condition and hit count stay.
A line with no code is refused, as for a breakpoint. A plain click on the
gutter still toggles an ordinary breakpoint.

Each time the line runs, the message, with the values filled in, appears in
the Debug window's console. A condition or a hit count, set in
**Edit Breakpoint**, decides which runs of the line log.

A message can also say where it ran, with Visual Studio's tracepoint tokens:
`$FUNCTION` for the function or method, `$CALLER` for the one that called it,
`$CALLSTACK` for the whole call stack (one frame per line, below the message),
and `$TID` and `$TNAME` for the thread's id and name, as in
`total = {total} in $FUNCTION, called from $CALLER`. No debugger knows these
tokens, so a logpoint that uses one pauses the program briefly at each hit
while Editora writes the message, then lets it go on.

![A JavaScript session paused on line 20 of shelf.js, the logpoint's blue diamond on line 13, and the Debug window's console showing four logged lines: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 and 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Each pass through the loop logs a line in the console; the program never stopped there.")

Editora's own JVM debugger, which debugs [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) and
[Scala scripts](/docs/scala#debugging), doesn't support logpoints yet: a
logpoint there isn't set, and its hover says why. netcoredbg, the C# debugger, doesn't log them itself, so
Editora does: at each hit the program pauses briefly, each `{expression}` is
evaluated where it stopped, the message is written in the Debug console, and
the program goes on. The editor isn't taken to the line, and the stop isn't
kept in [Debug History](/docs/debugging-threads#debug-history).

## Temporary breakpoints

A temporary breakpoint is removed once the program stops on it, so it stops
the program only once. **Debug: Toggle Temporary Breakpoint**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 in the IntelliJ keymap, ⌥⇧⌘F8 on macOS) works
on the caret line:

- on a line without a breakpoint, it adds a temporary one;
- on a line with an ordinary breakpoint, it makes that breakpoint temporary,
  keeping its condition and hit count;
- on a line with a temporary breakpoint, it removes it.

The command is also in **Run ▸ Breakpoints** and the editor's right-click
**Breakpoints** submenu. In **Edit Breakpoint**, **Remove once hit** turns any breakpoint into a
temporary one, or back.

A temporary breakpoint's dot carries a "1" (one with a condition or a hit count
shows the "=" bars instead), and its hover and its row in **Debug: Breakpoints…**
say *Removed once hit*. When the program stops on it, Editora removes it, also
from the running session, and the status bar says *Temporary breakpoint on line
N hit and removed.* A temporary breakpoint with a condition or a hit count is
removed only when it actually stops the program. A logpoint never stops the
program, so it is never removed.

## Recording breakpoints

A recording breakpoint keeps a stop instead of staying stopped. Each time it
is hit, [Debug History](/docs/debugging-threads#debug-history) keeps that stop, with its call stack,
the stopped frame's local values, your watches and the line's inline values,
and the program goes on at once. The editor does not jump to the line, and the
Debug console notes each one as *Recorded stop n:* followed by where it was.
Afterwards, Back, Forward and Show Value History read the recorded stops as
any other, so you can follow how a value changed over many passes of a loop
without stepping through each one. This is what Visual Studio's tracepoints and
IntelliJ's non-suspending breakpoints do, with the values kept instead of
logged.

**Debug: Toggle Recording Breakpoint** (`debug.toggleRecordingBreakpoint`, in
**Run ▸ Breakpoints** and the editor's right-click **Breakpoints** submenu) works
on the caret line:

- on a line without a breakpoint, it adds a recording one;
- on a line with an ordinary breakpoint, it makes that breakpoint record,
  keeping its condition and hit count;
- on a line with a recording breakpoint, it removes it.

In **Edit Breakpoint**, **Record and continue** turns any breakpoint into a
recording one, or back. A recording breakpoint is drawn purple with a ring,
and its hover says *Recorded in Debug History; the program goes on*. A
condition or a hit count still decides when it records. A logpoint never stops
the program, so it records nothing.

A session records at most 500 stops. After that, a recording breakpoint stops
the program as an ordinary one does, and the status bar says why. It also
stops as usual when Debug History is turned off in **Settings → Debugging →
History**, since there is nowhere to keep the stop.

## Triggered breakpoints

A triggered breakpoint waits until another breakpoint is hit. Until then it
does not stop the program; from then on it stops like any other breakpoint,
for the rest of that debug session. The next session it waits again. Use one
when a line runs often but only matters after something else has happened: a
breakpoint in a loop that should stop only once a particular request has
come in, for example. This is VS Code's triggered breakpoint, IntelliJ IDEA's
*Disable until hitting the following breakpoint* and Visual Studio's *Only
enable when the following breakpoint is hit*.

**Debug: Add Triggered Breakpoint…** (`debug.addTriggeredBreakpoint`) works on
the caret line. It lists the other line breakpoints, with their file, line and
code; choose the one to wait for. The line gets a breakpoint if it has none,
and an ordinary one keeps its condition and hit count. The breakpoint it waits
for already is ticked, and choosing it again makes the breakpoint stop as
usual. The list leaves out any breakpoint that waits, directly or through
others, for this one, so two breakpoints never wait for each other. With no
other breakpoint to wait for, the status bar says to set that one first. The
command is in the palette, **Run ▸ Breakpoints**, the editor's right-click
**Breakpoints** submenu and a breakpoint's gutter menu. In **Edit
Breakpoint**, the **Wait for** field does the same; choose *No other
breakpoint* to stop waiting.

![shelf.js with breakpoints on lines 12 and 13 and, on line 21, a breakpoint carrying an hourglass; over the editor, the Debug: Add Triggered Breakpoint… list for line 21 with shelf.js:12 const subtotal = item.price * item.qty; ticked and shelf.js:13 total += subtotal; below it](/screenshots/docs/debug-triggered-breakpoint.png "A triggered breakpoint on line 21 waits for the one on line 12.")

A triggered breakpoint carries an hourglass on its dot, and its hover says
*Waits until shelf.js:12 is hit*. While a session runs and its trigger has not
been hit, it is drawn hollow and its hover says *Waiting: shelf.js:12 has not
been hit in this session*. When the trigger stops the program, the status bar
and the Debug console say so, such as *shelf.js:12 was hit: the breakpoint that
waits for it now stops*. A [recording breakpoint](#recording-breakpoints) can
be a trigger too: it records the stop and lets the waiting breakpoints stop.

The waiting is done by Editora, not by the debugger, so triggered breakpoints
work with every debugger Editora runs, and in files that are not open. They are
saved with the project's breakpoints, and the link holds when you edit the file
and the lines move. If you remove the breakpoint it waits for, a triggered
breakpoint becomes an ordinary one and stops at once. Only line breakpoints can
be triggers; a [method breakpoint or field
watchpoint](#method-breakpoints-and-field-watchpoints) can't.

## Breakpoint filters

A breakpoint on a line many threads or callers pass through can be told to stop
only for the ones you care about, as IntelliJ IDEA's breakpoint filters do.
[Edit Breakpoint](#edit-breakpoint) has three fields for it:

- **Only in threads:** stops only in threads whose name matches, such as
  `worker-*`.
- **Only when called from:** stops only when the function that called this one
  matches, such as `OrderService.save`.
- **Only on the object marked:** stops only when `this` (`self` in Python, Ruby
  and Rust, `$this` in PHP) is the object you gave that label with
  [Mark Object](/docs/debugging-values#marking-objects).

Patterns are separated by commas, `*` and `?` are wildcards, `!` before a
pattern excludes it, and case is ignored: `worker-*, !worker-0` is every
worker but the first. A breakpoint with filters is drawn as conditional, and
its hover and the breakpoints list name them, such as *Only in threads:
`worker-*`*.

The filters are checked by Editora, not by the debugger, so they work with
every language. At each hit Editora looks at the thread, the caller and the
object, and when one doesn't match, lets the program go on without showing the
stop. A filtered breakpoint's [hit count](#edit-breakpoint) and
[log message](#logpoints) count only the hits that pass the filters.

To stop on one object, mark it at the breakpoint's first stop: while no object
carries the label, the instance filter lets every hit through, and once one
does, the next stops are that object's.

## Breakpoint groups

Breakpoints can be put in named groups, as in IntelliJ IDEA, and a whole group
turned on or off at once: the breakpoints for one bug, or for one part of the
program, can stay set while you work on something else.

**Debug: Move Breakpoint to Group…** (`debug.moveBreakpointToGroup`) asks for
the group of the caret line's breakpoint: pick one of the groups there are,
type a new name, or leave it blank for none. It is in **Run ▸ Breakpoints**, the
editor's right-click **Breakpoints** submenu and a breakpoint's gutter menu. On
a line without a breakpoint, the status bar says so. In **Edit Breakpoint**,
the **Group** field does the same.

**Debug: Enable / Disable Breakpoint Group…** (`debug.toggleBreakpointGroup`)
lists the groups, each with how many breakpoints it has, ticked (✓) when all of
them are on and marked – when only some are. Choosing a group turns all its
breakpoints on, or all off when they are all on already. A running session is
told at once. Breakpoints in files that are not open follow too, and so do
method breakpoints and field watchpoints that came into a group from
[an imported file](#exporting-and-importing-breakpoints).

In **Debug: Breakpoints…**, each row names its group, typing a group's name
lists its breakpoints, and Alt+G turns the selected row's group on or off.

![The Breakpoints list over shelf.js: shelf.js:12 and shelf.js:13, hollow, marked Disabled · Group: checkout, and shelf.js:21 marked Waits until shelf.js:12 is hit · Group: report; the key line ends with Alt+G group on/off and Alt+M mute all](/screenshots/docs/debug-breakpoint-groups.png "The Breakpoints list with the checkout group turned off.")

## Exporting and importing breakpoints

**Debug: Export Breakpoints…** (`debug.exportBreakpoints`) writes your
breakpoints to a file you can keep, or share with a teammate, as Visual
Studio's Export Breakpoints does. When some breakpoints are in groups, it first
asks whether to write all of them or one group's. The file keeps each
breakpoint's condition, log message, hit count, lambdas, whether it records or
is removed once hit, its group, and the breakpoint it waits for, along with
method breakpoints and field watchpoints. Files inside the project are written
relative to it, so the file works in another copy of the project. The code of a
line in an [encrypted file](/docs/encrypted-files) is left out of it.

**Debug: Import Breakpoints…** (`debug.importBreakpoints`) sets the breakpoints
of such a file again. Each one goes on the line its code is on now, so edits
since the export don't put it on the wrong line. A line that already has a
breakpoint keeps its own, and breakpoints in files that aren't there are
skipped. The status bar counts them, such as *Imported 5 breakpoints; 1 already
set, 0 in files not found.* A running session gets the imported breakpoints at
once, in open files and closed ones. A file that isn't an Editora breakpoints
file, or one written by a newer Editora, is refused, and nothing is imported.

Both commands are in **Run ▸ Breakpoints** and the palette.

## Lambda breakpoints

In Java, a line breakpoint stops once, when its line runs, and never inside a
lambda on that line. On `items.forEach(x -> System.out.println(x));` it
stops before `forEach` is called, not each time the lambda's body runs, because the body
runs later, as code of its own. A lambda breakpoint stops there. In JavaScript
and TypeScript the same goes for arrow functions and function expressions:
on `items.filter((item) => item.price < 1)`, a lambda breakpoint stops in
`item.price < 1` once for each item.

**Debug: Toggle Lambda Breakpoint** (`debug.toggleLambdaBreakpoint`) sets a
breakpoint that stops inside the lambda the caret is in, or the first one on
the caret's line, each time its body runs, with the lambda's parameters in
Variables. Its keys are Shift+F9 (⇧F9 on macOS) in the VS Code, CUA and Sublime
Text keymaps and `C-c C-d S-l` in the Emacs keymap. It is in
**Run ▸ Breakpoints**, and in the editor's right-click **Breakpoints** submenu on
a line that starts a lambda.

- On a line without a breakpoint, it adds one that stops only in that lambda.
- On a line with a breakpoint, it adds that lambda to the places it stops.
- On a lambda the breakpoint already stops in, it takes the lambda away, and
  removes the breakpoint when it stops nowhere else.

The status bar says which, such as *Breakpoint in lambda 1 on line 12.* On a
line that starts no lambda, it says so, and in other languages it says lambda
breakpoints are for Java, JavaScript and TypeScript files.

Right-click a breakpoint's dot on a line with lambdas to choose where it
stops, in any combination: **Stop on the Line** (**Debug: Toggle Stop on the
Line**, `debug.toggleStopOnLine`, on the caret's line), and **Stop in Lambda 1**,
**Stop in Lambda 2**… for each lambda the line starts, numbered from the left,
each followed by the start of its lambda.
At least one stays on: with no lambda checked, the breakpoint stops on the line
again.

![Shelf.java with a breakpoint on line 56, .filter(item -> item.price() < 1.0), its dot carrying a λ, and the dot's right-click menu: Edit Breakpoint…, Disable Breakpoint, Remove Breakpoint, Stop on the Line unchecked, Stop in Lambda 1: item -> item.price() < 1.0) checked, and Breakpoints…](/screenshots/docs/debug-lambda-breakpoint.png "A lambda breakpoint: the λ on its dot, and the menu that chooses where it stops.")

Such a breakpoint carries a λ on its dot, and its hover says *Also stops in
lambda 1* or *Stops only in lambda 1*. It keeps its condition, hit count and
log message for every place it stops, and is saved with the project's
breakpoints. Lambdas are kept by their number on the line, so editing earlier
in the line doesn't lose them; when the line no longer has that lambda, the
breakpoint stops on the line instead.

In JavaScript and TypeScript, the lambdas of a line are its arrow functions
(`async` ones and those with a TypeScript return type, such as
`async (id): Promise<Item> => …`, included) and the `function` expressions
that don't begin the line, such as a callback passed as
`function (item) { … }`. A function declaration that begins its line needs no
lambda breakpoint: a line breakpoint there already stops in it. Arrows inside
strings, template literals and comments don't count. The breakpoint stops where
the function's body starts: the expression after `=>`, or the first statement
inside its braces.

Java, JavaScript and TypeScript have lambda breakpoints. The other JVM
languages and the other debuggers use line breakpoints.

## Inline breakpoints

A line breakpoint stops where its line starts. On `load(); render(items);` it
stops before `load()` runs. An inline breakpoint stops at a position later in
the line instead: before `render(items)`, once `load()` has run.

**Debug: Toggle Inline Breakpoint** (`debug.toggleInlineBreakpoint`) puts one
at the caret. It is in the editor's right-click **Breakpoints** submenu in
Java, JavaScript and TypeScript files, and in the command palette; it has no
key of its own. Where it goes depends on the debugger:

- **While debugging with the JavaScript debugger, or the Java debugger on a
  line that already has a breakpoint,** Editora asks the debugger where the
  line can stop. The breakpoint goes at the last of those positions at or
  before the caret.
- **In JavaScript and TypeScript with no debugger running,** it goes at the
  start of the word at the caret. The debugger moves it to the nearest place
  it can stop when the session starts.
- **In Java, with the caret in a lambda,** it is a
  [lambda breakpoint](#lambda-breakpoints) in that lambda.
- **Other languages** need a running debugger that says where its lines can
  stop. Python's and the Rust/C/C++ debuggers (CodeLLDB, GDB) don't report
  columns, so this is for JavaScript, TypeScript and Java for now.

On a line without a breakpoint, it adds one that stops only there. On a line
with a breakpoint, it adds that position to where it stops. Again at the same
position, it takes the position away, and removes the breakpoint when it
stops nowhere else. The status bar says which, such as
*Inline breakpoint on line 12, column 9.*

Each position shows a small red dot in the code, grey while the breakpoint is
off. The breakpoint's dot in the gutter carries the λ that lambda breakpoints
have, and its hover says *Also stops at column 9* or *Stops only at column 9*.
The positions are saved with the project's breakpoints. They follow typing on
their line; a position after a line break you type or delete there is
dropped.

## Method breakpoints and field watchpoints

In Java, a breakpoint can be on a method or a field instead of a line.

**Debug: Toggle Method Breakpoint** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) stops the program when the method the caret is in is entered,
before its body runs. It covers every overload of that name in that class, but
not the method in a subclass. **Debug: Toggle Field Watchpoint**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) stops the program when the
field declared on the caret line is assigned, in any instance of the class.
Run either again on the same method or field to remove it; the status bar says
what was added or removed. Both are in **Run ▸ Breakpoints**. The IntelliJ IDEA
keymap has no keys for them.

Away from a method or field, they ask for one by name: the class, `#`, and the
member, such as `com.example.Order#total` or `com.example.Order#count`. The
prompt starts with the caret's class filled in. A nested class is written with
`$`, as in `com.example.Order$Line#price`. `com.example.Order::total` and
`com.example.Order.total()` are read the same way.

While the program is paused, **Break When Value Changes** in the Variables
tree's right-click menu (`debug.watchSelectedField`) sets a field watchpoint on the field a row shows, such
as a field of `this` or of an object you unfolded. A local variable can't be
watched, and the status bar says so.

Method breakpoints and field watchpoints are saved per project with the line
breakpoints, and every Java session gets them. **Debug: Breakpoints…** lists
them after the line breakpoints, as *Method breakpoint* or *Field watchpoint,
stops on assignment*. There Alt+E enables or disables one, Alt+D removes it,
and Enter opens the method or field, found through the Java language server.
**Mute Breakpoints** mutes them with the others, and
[Force Run to Cursor](/docs/debugging-values#force-run-to-cursor) runs past them. When one stops the program,
the Debug window's state line says *Suspended on entering a method* or
*Suspended on a field access*.

Each one is marked in the gutter on its member's declaration line, in an open
Java file: a dot with an arrow into it for a method breakpoint, on the line of
every overload it stops in, and a dot with an eye for a field watchpoint. A
mark is gold when the breakpoint has a condition or a hit count, grey when it
is disabled, and faded while breakpoints are muted. Hover it to see what it is,
such as the method's name and *Method breakpoint*; click it to remove it.
Right-click it for **Disable Breakpoint** or **Enable Breakpoint**,
**Remove Method Breakpoint** or **Remove Field Watchpoint**, and
**Breakpoints…**. From the keyboard, **Debug: Enable or Disable Method
Breakpoints on Line** (`debug.toggleMarkedMembersEnabled`) and **Debug: Remove
Method Breakpoints on Line** (`debug.removeMarkedMembers`) act on the marks of
the caret's line. The mark follows its member as you edit. When a line has a
line breakpoint too, the gutter shows the line breakpoint, and a click on an
unmarked line still sets a line breakpoint.

![Shelf.java with a field watchpoint's mark, a dot with an eye, beside line 13, private final List\<Item\> items;, and a method breakpoint's mark, a dot with an arrow into it, beside line 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "A field watchpoint marked on its field and a method breakpoint on its method.")

The marks are placed from the Java language server's outline of the file, so
without it there are none; the breakpoints still stop the program. Only the
Java debugger has method breakpoints and field watchpoints.

## Exception breakpoints

**Debug: Exception Breakpoints…** (`debug.toggleExceptionBreakpoints`) lists
the exception filters of the debugger for the current session's language (or
the active file's, when no session runs). A checkmark marks the ones that are
on; choosing one turns it on or off, also during a session.

| Language | Filters | On at the start |
| --- | --- | --- |
| Python | Raised Exceptions, Uncaught Exceptions, User Uncaught Exceptions | Uncaught Exceptions |
| Java | Caught Exceptions, Uncaught Exceptions | none |
| JavaScript | Caught Exceptions, Uncaught Exceptions | none |
| Groovy, Kotlin, Clojure, Scala | Caught Exceptions, Uncaught Exceptions | Uncaught Exceptions |
| Rust | Rust: on panic | Rust: on panic |
| C and C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | none |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | none |
| Dart and Flutter | All Exceptions, Uncaught Exceptions | Uncaught Exceptions |
| JavaScript in Firefox | All Exceptions, Uncaught Exceptions, Debugger Statements | Debugger Statements |

Go has none to choose: Delve stops on a panic by itself. Lua's debugger stops
on an uncaught error by itself too. Elixir and PowerShell have none, and Bash
has no exceptions.

### Exception filter conditions

Some debuggers take a condition on their own exception filters: the
JavaScript debugger's Caught and Uncaught Exceptions, for one.
**Debug: Exception Filter Condition…** (`debug.exceptionFilterCondition`)
offers the filters of the running session's debugger that take one and asks
for the condition, which the debugger checks when an exception is thrown: it
stops only when the condition holds. What a condition may name is the
debugger's own; the JavaScript debugger calls the exception `error`, as in
`error.name === "TypeError"` or `error.message.includes("timeout")`. The prompt
says what the debugger told Editora about it. Giving a condition to a filter
that is off turns the filter on; a blank condition clears it. The Exception
Breakpoints list shows each filter's condition after its name, and the
conditions are kept with the project.

This is not the condition of an
[exception breakpoint by type](#exception-breakpoints-by-type), which Editora
evaluates in the frame that threw, for every debugger. A filter condition is
the debugger's, so only debuggers that offer one have them, and only once a
session has started can Editora tell which of its filters take one.

**Debug: Break on Caught Exceptions** stops wherever an exception is thrown,
even one the program catches. **Debug: Break on Uncaught Exceptions** stops on
an exception that nothing catches. Both are in Run ▸ Breakpoints, checked when on,
and in the menu of the ⚠ button in the Debug window's toolbar. While either is
on, the ⚠ is drawn in the accent colour, and its tooltip says which are on.
They act on the running session's language, or else on the active file's, and
Editora keeps your choice for each project. To stop only on some Java exception
classes, list them, separated by commas, in **Exception breakpoints: only these
classes** on the Java card of **Settings → Debugging** (for example
java.lang.IllegalStateException). Left blank, both stop on every exception.

At an exception stop, the line that threw is drawn red, the
[exception card](#exception-card) opens under it, and the exception's type and
message are the top row of Variables.

A session starts with the filters its debugger turns on by default, so a
Python program stops where an uncaught exception is raised, with the
exception's type and message in the Debug window and the status bar. In
Python, `sys.exit()` with a non-zero code also counts as an uncaught exception;
Continue then ends the program. Editora keeps your choice for each language and
each project.

## Exception breakpoints by type

To stop only on some exceptions, name their type, as IntelliJ IDEA's exception
breakpoints do. **Debug: Add Exception Breakpoint…**
(`debug.addExceptionBreakpoint`, also in **Run ▸ Breakpoints**) opens a form
with:

- **Exception type**: a type, or patterns separated by commas. `*` and `?` are
  wildcards and `!` before a pattern leaves it out, so `java.io.*`, `*Error`
  and `!InterruptedException` all work. A pattern matches the full type or its
  last part, so `KeyError` matches Python's `KeyError`. Blank is any type.
- **Language**: the language whose exceptions it is for.
- **Condition** (optional): an expression evaluated where the exception was
  thrown. `KeyError` with `order.id == 42` stops on that one order's error and
  lets the rest go by.
- **Enabled**.

When the program is stopped on an exception, the form offers that exception's
type. Subclasses are not matched by themselves: name them, or use a pattern
such as `*IOException`.

The program then stops only on an exception that matches; the others go by.
An exception nothing catches always stops, and while **Break on Caught
Exceptions** is on, every exception stops as before. If the condition can't be
evaluated, the program stops and the status bar says why.

Exception breakpoints are listed in **Debug: Exception Breakpoints…**, after
the debugger's own filters. Choose one to edit it, turn it off or remove it.
They are kept per project, with the other breakpoints, and work with every
language whose debugger stops on exceptions.

## Exception card

When the program stops on an exception, a card opens under the line that threw
it, once per stop. Its title says what kind of stop it is:

- **Uncaught exception**, in red, for an exception that nothing catches;
- **Exception (caught)** for one the program catches;
- **Exception** when the debugger doesn't say which. The Java debugger says
  which.

Below the title are the exception's type and its message. When the debugger
sends them, the card also lists the exceptions that caused it, each on a
**Caused by** line, and the stack trace. The Python and JavaScript debuggers
send them; the Java debugger sends only the type and the message.

- **Copy** copies the type, the message, the causes and the stack trace; so
  does **Debug: Copy Exception** (`debug.copyException`).
- **Don’t Stop on Caught Exceptions** appears on a caught exception while
  **Break on Caught Exceptions** is on, and turns that off, so the program no
  longer stops on exceptions it catches.

The card never takes focus, so typing stays in the editor. Esc in the editor,
the card's ✕ or a click anywhere else closes it, and so do Continue, a step,
picking another frame in the call stack, or the session ending. It follows its
line when you scroll, and closes when the line leaves the screen.

**Debug: Show Exception** (`debug.showException`, in **Run ▸ Debugger** while
the program is paused) opens the card again. If another frame is shown, it goes
back to the frame that threw first. When the program did not stop on an
exception, the status bar says so.
