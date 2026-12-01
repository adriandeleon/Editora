---
title: "Stepping & inspecting values"
description: "Stepping, running to the cursor and stepping backward; the Variables tree, watches, evaluating expressions and the ways to view a value."
category: Run & debug
order: 5
---

Part of [Debugging](/docs/debugging), which starts a session, describes the Debug window and lists every debugger command.

## Stepping

Step Over, Step Into and Step Out move the program a line at a time, Continue
runs it to the next breakpoint, and Pause stops it where it is; their keys are
in [Commands and menus](/docs/debugging#commands-and-menus).

### Force Run to Cursor

**Run to Cursor** (`debug.runToCursor`) runs the program to the caret's line
and stops there, unless a breakpoint on the way stops it first.
**Force Run to Cursor** (`debug.forceRunToCursor`) runs to the caret line as Run to Cursor does, but no
breakpoint or logpoint on the way stops it, in any file. Exception breakpoints
still stop the program. The breakpoints are back at the next stop, wherever
that is: the caret line, an exception, or Pause. Its keys are `C-c C-d S-u` in
the Emacs keymap and Ctrl+Alt+F9 (⌥⌘F9 on macOS) in the IntelliJ IDEA keymap;
it is also in **Run ▸ Stepping** and, while the program is paused, in the
editor's right-click menu.

While the program is paused, pointing at a line number turns it into an arrow,
and its tooltip names the line: click it to run to that line, as Run to Cursor
does, or Shift+click it to get there past every breakpoint on the way, as Force
Run to Cursor does.

### Jump to Line

**Jump to Line** moves the program to another line without running the code in
between. It needs a debugger that can do that: Python's debugpy can. The Java
and JavaScript debuggers cannot, and Jump to Line then says it is not supported.

### Step timing

After a step or Continue, the time the program ran until it stopped appears
faintly after the line it stopped on, as Visual Studio's PerfTips show it.
**Show how long each step took**, at the top of **Settings → Debugging** (on by
default), turns it off.

### Don't step into

**Don't step into**, in **Settings → Debugging**, lists code that Step Into
goes over: a step that lands there leaves at once. An entry can name:

- a class or package: `com.shop.util.*`
- a module: `requests`
- a function: `fmt.*`, `std::*`
- a file: `**/vendor/**`

`*` stands for any text. Each entry is for one language or every language, and
has its own on/off switch. **Add…**, **Edit…** and **Remove** change the list.

To add the code you are in, right-click a frame in the call stack and choose
**Don't Step Into This…** (`debug.dontStepIntoFrame`, also in
**Run ▸ Stepping**). It offers the frame's code as its language names it: the
class in Java, the file in Python (or the npm package in JavaScript), the
package in Go and C#, or the outer namespace in C++ and Rust.

A breakpoint inside code on the list still stops. The Java, Python and
JavaScript debuggers, and the other JVM languages', skip the code themselves;
with Go, Rust, C and C++ and the rest, Editora steps back out when a step
lands there.

### Stepping backward

In a session that can run the program backward, the Debug window has two more
buttons: **Step Back** (`debug.stepBack`) goes back over the last statement, with the
variables as they were before it, and **Reverse Continue**
(`debug.reverseContinue`) runs backward to the previous breakpoint, or as far
back as the program was recorded. Both are also in **Run ▸ Stepping** and,
in the Debug window, on the keys `b` and Shift+C. Unlike
[Debug History](/docs/debugging-threads#debug-history), which shows a stop as it was without touching
the program, these move the program itself back, and you can step forward
again from there.

For C and C++ debugged with **GDB** (**C and C++ debugger** on the
[Rust, C and C++ card](/docs/c-cpp#debugging) of **Settings → Debugging**), turn
on **Record Execution** (`debug.toggleRecording`, a toggle button in the Debug
window and in **Run ▸ Stepping**) while the program is paused. GDB records the program from there, the Debug window's
state line says *recording*, and Step Back and Reverse Continue go back over
what ran since. Run it again to stop recording. Recording slows the program
down a great deal, so turn it on just before the part you want to replay, not
at the start. GDB's recorder needs nothing installed, and it records up to
200,000 machine instructions by default. In a GDB session, Step Back and
Reverse Continue are there from the start but disabled until Record Execution
is on.

A debugger that says it can step back by itself is used as it is: the buttons
show in its sessions, and Record Execution is not needed. In a session that
can't run backward, the commands are greyed out in the command palette and say
why.

## Inspecting values

The line the program is stopped on is amber, with an arrow in the gutter, and
it is scrolled into view below any sticky header. Inline values appear only on
the lines up to the stopped line. When the file's language server can say
which values belong on which lines (LSP inline values, which Roslyn's C#
server offers when you set it as the C# server; most servers do not yet),
Editora shows the server's values instead of its own guess.
Expressions it names are shown only when evaluating them cannot change your
program. Hovering a name shows its value once the
mouse rests; names in comments and strings are skipped. **Debug: Show Value at
Caret** (`C-c C-d v`) does the same from the keyboard.

A plain value, such as a number, shows on one line. An object, array or
collection shows as a tree that opens with its first level unfolded; unfold a
row to see its fields or elements. A Java `String` shows its whole text,
wrapped, under a line that gives its length, with a **Copy Value** button. A
big array comes a page at a time: its last row is "Show N more…". Right-click a
row for **Copy Value**, **Add to Watches** and **Pin to Line**, which
[pins](#pinned-values) its expression to the line the popup opened for; a
one-line value's menu has Copy Value and Pin to Line. The popup closes with Esc or when the mouse leaves it. When you open
it with Show Value at Caret, the keyboard works it while it is open:

| Key | Action |
| --- | --- |
| Up / Down | Move between rows |
| Right | Unfold the row |
| Left | Fold the row, or move to its parent |
| Enter | Unfold or fold the row, or load the next page on "Show N more…" |
| Shift+Enter | Add the row's expression to Watches |
| Ctrl+C (⌘C on macOS) | Copy the row's value |
| Esc | Close the popup |

Any other key closes the popup and does its usual thing in the editor. When the
popup was opened by the mouse, any key closes it.

Emoji and other characters outside the Basic Multilingual Plane show as
written in Java string values: in Variables, watches, the hover popup and
inline values. One limit remains, from a bug in the Java language server's
debugger: a string that an evaluation builds, such as `name + "!"`, and the
text inside a `toString()` result can still show such characters garbled.

After a step or any other stop, a value in Variables or Watches that changed
since the previous stop is **highlighted**: its row is tinted and the value is
bold, keeping its colours. Each frame is compared with what that same frame
showed at the previous stop, so after you step out of a call, the caller's
variables are compared with what they were before the call. A variable that
was not there before, such as one just declared, is not highlighted, and a new
session starts with nothing to compare. Choosing another frame and coming back,
or setting a value, keeps the highlights of the current stop.

### The Variables tree

In the Variables tree, the right-click menu has **Copy Value** (a string is
copied without its quotes and escapes), **Copy Name**, **Copy as Expression**,
**Add to Watches**, which adds the row's whole expression, such as
`order.items`, **Set Value…**, **Jump to Type Source**,
[Go to Index…](#long-lists-and-arrays) on a long list or array, in Java
[Break When Value Changes](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) on a
field, [Mark Object…](#marking-objects) on an object,
[View As](#viewing-a-string-as-json-xml-or-text) on a string, and **Show
Numbers as Hexadecimal**. Ctrl+C (⌘C on macOS) copies the selected value, and Delete removes the selected
[watch](#watches) or evaluate result.

**Copy as Expression** copies what gives the value in the stopped code, as the
debugger itself names it: `items.get(0)` in Java or `d['k']` in Python, rather
than `items[0]`. Add to Watches, Set Value and View As use the same
expression. **Jump to Type Source** opens the class the value really has, which
may be a subclass of the variable's type, in your code or the JDK's; it is
offered where the file's language server can find a type by name.

Each of these rows is also a command that acts on the selected row, so it can
be given a key under Settings → Keymaps: **Debug: Copy Selected Value**
(`debug.copySelectedValue`), **Debug: Copy Selected Name**
(`debug.copySelectedName`), **Debug: Copy Selected Variable as Expression**
(`debug.copySelectedExpression`), **Debug: Add Selected to Watches…**
(`debug.watchSelected`) and **Debug: Jump to Type Source of Selected Value**
(`debug.jumpToSelectedType`); the other rows' commands are named in their
sections below.

In Java, **Set Value…** sets a number, boolean, character or String directly,
and an `Integer`, a record or an enum variable by assigning what you type as an
expression, such as `Color.RED`.

In Java, an object whose class has its own `toString()`, such as a record, an
enum or a date, shows that text after its type, for example
`Main$Point@17 "Point[x=3, y=4]"`, and still unfolds to its fields. A boxed
number, such as an `Integer`, shows just its value: `42`. A lambda reads
`lambda@19`. Variables, watches, inline values and the hover popup all show
values this way. A Variables row shows at most 200 characters of a value; Show
Value and Copy Value give the whole text.

Each `toString()` is your program's own code, run once per object at each stop,
so a stop gives them 1.5 seconds in all. A row whose `toString()` has not
answered by then reads *(toString() not loaded yet: click to load)*, and loads
when you click it, press Enter on it or unfold it. After Pause, objects read
`Type@id` with *(toString() not available after Pause)*. While a `toString()`
has not returned, the debugger takes no other request, and the status bar says
so: wait, or press Stop. **Show toString() values** on the Java card of
**Settings → Debugging** (on by default) turns these calls off: objects then
read `Type@id`, from the next debug session.

### Autos

At each stop, the end of the Variables view has an **Autos** list, as Visual
Studio has: open it to see the values of the variables and fields used on the
line the program stopped at and on the line before. Once you open it, it stays
open from stop to stop. It works with every debugger Editora runs.

### Return values

When a step leaves a function, Variables shows what the function returned,
first in the caller's locals, as `(return) name`. This works in Python, and in
Kotlin, Groovy and Clojure on Editora's own JVM debugger, for the function you
step out of. JavaScript's debugger shows a "Return value" of its own.

### The call stack

The thread list leaves out the JVM's own housekeeping threads and puts the
stopped thread first, marked "(paused)". The [Threads view](/docs/debugging-threads#threads-view)
shows every thread at once. After the program ends, the state line
keeps "Exited with code N".

A deep stack lists its top 50 frames first, then a row such as
*… 250 more frames (click to list them)*: choosing it lists the frames below,
up to 1,000 in all. Stepping stays quick in a deep recursion or framework stack.

**Copy Call Stack**, in the call stack's right-click menu, copies the shown
thread's whole stack as text (the frames not listed yet are fetched first), ready to paste into a bug report or a chat.
Ctrl+C (⌘C on macOS) in the call stack does the same. Frames folded into one
row are copied too. The text reads like a Java stack trace: the thread's name,
then one line per frame, top frame first:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

A frame without a source file is copied with its name only.

### Evaluating expressions

While the program is paused, an expression can be evaluated in the frame
selected in the call stack, as in IntelliJ IDEA: in the field at the top of
Variables, in an Evaluate window, or with Alt+click in the editor. An
expression may call a method, such as `items.add(7)`, and the call runs in
your program. After an evaluation, Variables, watches and inline values are
fetched again, so an assignment such as `count = 5` shows at once. An
expression that throws says what it threw, such as *The expression threw
NullPointerException in length()*.

Expressions are evaluated only at a stop. While you look at an earlier stop in
[Debug History](/docs/debugging-threads#debug-history), the fields say to go back to the live stop
first. A step pressed while an evaluation runs is refused, and the status bar
says why.

#### The evaluate field in Variables

The Debug window's Variables start with an evaluate field. Type an expression
and press Enter: its result is the first row of the tree, and an object, list
or map opens under it, a row per field or element. Those rows work like any
other Variables row, with **Set Value…**, **Copy Value**, **Copy Name** and
**Add to Watches** in their right-click menu. The result stays until the
program moves on; **Clear Result**, in the result row's menu, or Delete on it,
removes it sooner (`debug.clearResult`).

The button beside the field adds the expression to [Watches](#watches), so you
can follow it at every stop (`debug.watchEvaluated`). **Debug: Focus Evaluate Field**
(`debug.focusEvaluate`) puts the keyboard in the field from anywhere.

#### The Evaluate window

**Debug: Evaluate Expression** (`debug.evaluate`: Alt+F8 in the IntelliJ IDEA
keymap, `C-c C-d x` in Emacs, and in the editor's right-click menu while the
program is paused) opens an **Evaluate** window. It opens with the selection,
or the expression at the caret, ready to evaluate or to type over. The window
is not modal: keep it beside the editor while you step, or open several at
once, each with its own expression.

Enter, or the **Evaluate** button, shows the result below as a tree, which
opens like the one in Variables, with Copy Value, Copy Name and Add to Watches
on its rows. A failure shows the debugger's reason in its place. The line
beside the buttons, *Evaluates in …*, names the frame the window evaluates in,
with its line and file. While the program runs, the line says it is not paused and Evaluate is
greyed out. **Add to Watches** adds the expression to Watches, and the
History button beside the field (`debug.evaluateHistory`) lists your last expressions; pick one to put it
back in the field. Esc or **Close** closes the window. After the program moves
on, the last result can still be read but not unfolded; evaluate again for the
new stop.

To type in the evaluate field in Variables instead, use
[Focus Evaluate Field](#the-evaluate-field-in-variables).

#### Typing an expression

The evaluate field and the Evaluate window's field are small code editors:

- They are **highlighted** in the language the program is stopped in.
- They take your **keymap's** motion and editing keys. In the Emacs keymap
  that is `C-a` and `C-e`, `M-f` and `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` and `C-y`, and `C-/` to undo.
- **Completion** lists what the debugger can complete: press Ctrl+Space, or
  type `.` (see below).
- They share one **history**, kept between sessions. Up and Down bring back
  the expressions you evaluated before; in Emacs, `C-p` and `C-n` do too at the
  first and last line, and so do `M-p` and `M-n`.
- **Shift+Enter**, or the expand button beside the field, turns it into a code
  fragment of several lines, where Enter starts a new line and **Ctrl+Enter**
  evaluates.

Java and JavaScript give a fragment's value: `int x = 2; return x * 3;` in
Java, or `let x = 2; x * 3` in JavaScript, shows 6. Python runs a fragment but
shows no value; evaluate an expression on its own to see one.

While the program is paused, **completion** works in the
[evaluate field](#the-evaluate-field-in-variables) over Variables, the
[Evaluate window](#the-evaluate-window), the Debug console's input field, the
Add Watch and Edit Watch prompts, and a breakpoint's condition and log message.
Press Ctrl+Space, or type `.`, to list what the debugger can complete in the
stopped frame. Keep typing to narrow the list, use Up and Down to move in it,
Enter or Tab to insert the selected item, and Esc to close it. In a field that
evaluates, Enter inserts the item and does not evaluate yet. In a log message, only the `{expression}` part at the caret is completed.
When the program is not paused, Ctrl+Space says under the field that
completion needs a pause. A breakpoint's condition is completed against the
frame the program is stopped in, not the breakpoint's own line.

#### Quick Evaluate

While the program is paused, **Alt+click** an expression in the editor to
evaluate it at once. Clicking a name evaluates it with the names before it, as
hovering does: `order.total` for the `total` of `order.total`, and `order`
alone for `order`. Clicking a method's name includes the call and its
arguments, so on `get` in `list.get(i + 1)` it runs `list.get(i + 1)`, which
hovering never does. Alt+click inside a selection evaluates the selection
instead. The value shows in the same
popup as a [hover](#inspecting-values), as a tree for an object, and an
expression that fails shows the debugger's reason. Unlike hovering, Quick
Evaluate runs code, so a call it evaluates has its effects. **Debug: Quick
Evaluate at Caret** (`debug.quickEvaluate`) does the same from the keyboard,
for the selection or the expression at the caret.

#### Time limit

An expression that calls a function which never returns, in a watch, the
Debug console or a hover, would hold the paused program for good. With GDB and
Python's debugger, the call is stopped after a time limit: the program stays
paused on the same line, and the next expression is evaluated there. Set it
with **Time limit** under **Evaluating expressions** in
**Settings → Debugging**: 10 s by default, or 5 s, 30 s, 60 s, 300 s, or
**Each debugger's own**. It applies from the next session on.

CodeLLDB stops such a call in a watch or a hover by itself. The Java,
JavaScript and Go debuggers have no limit to set: after 30 seconds Editora
stops waiting and says the program is still running the expression.

### Watches

A watch is an expression evaluated at every stop and listed under **Watches**
in Variables. Add one with **Add to Watches** in a Variables row's menu, the
button beside the [evaluate field](#the-evaluate-field-in-variables), the
Evaluate window, the editor's right-click menu while paused (**Debug: Add
Expression at Caret to Watches…**, `debug.addWatchAtCaret`), or
*Debug: Add Watch* (`C-c C-d w`). Delete, or **Debug: Remove Selected Watch**
(`debug.removeSelectedWatch`), removes the selected watch, and
[Undo Last Removal](/docs/undo-history#undo-last-removal) puts it back in its place, paused
or not. **Edit Watch…** (`debug.editSelectedWatch`) changes its expression.

A watch row's right-click menu has:

- **Pause Watch**: the watch stays listed, marked *(paused)*, but is not
  evaluated at each stop. Use it for an expression that is slow or that you
  need only now and then. **Resume Watch** evaluates it again at every stop.
  A paused watch stays paused in later sessions. Both are
  `debug.pauseSelectedWatch`.
- **Evaluate Once** (`debug.evaluateSelectedWatchOnce`), on a paused watch
  while the program is paused: evaluates it for the stop shown, and it stays
  paused.
- **Set Value…**, while the program is paused and the watch has a value: gives
  the watch's expression a new value, such as a variable, a field or an
  element. The prompt starts with the current value, and every watch and value
  shown is evaluated again afterwards. Python and JavaScript set the expression
  itself; Java, Go and C and C++ set the variable the watch names, and Java
  evaluates an assignment for a field such as `o.n`.
- **Remove All Watches**, also on the Watches heading: removes every watch.

### Pinned values

A pinned value is an expression kept on a line and shown at the end of that
line at every stop, as Visual Studio's pinned DataTips and IntelliJ's inline
watches are, so you can follow it next to the code instead of in Watches.

**Debug: Pin Value to Line** (`debug.pinValue`, in **Run ▸ Debugger**) pins the
selection, or the expression at the caret, to the caret's line. With neither,
it asks for an expression. Running it again on the same expression unpins it.
**Pin to Line** in the [value popup](#inspecting-values)'s right-click menu,
shown as *Pin `total` to Line 12*, pins the popup's expression to the line it
opened for (`debug.pinShownValue`). A line holds at most four pinned values. **Debug: Unpin Values on
Line** (`debug.unpinLine`) removes every value pinned to the caret's line. The
status bar says what was pinned or unpinned, and
[Undo Last Removal](/docs/undo-history#undo-last-removal) puts back a value, or a line's
values, that you unpinned.

At each stop, and when you pick another frame, every pinned value in the open
files is evaluated in the selected frame and painted after the values the
editor shows by itself, in the info colour:

```
◆ total = 3  ·  items.size() = 2
```

A value is cut to 60 characters. One that can't be evaluated there, such as a
variable not in scope, shows *unavailable:* and the debugger's message. The
values are cleared while the program runs and when the session ends.

![Shelf.java paused on line 52 in checkout, with total, subtotal and item.name() pinned to line 54, the loop's closing brace, which shows ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", and the Debug window below with the call stack and Variables](/screenshots/docs/debug-pinned-values.png "Three values pinned to one line, evaluated at the stop.")

Pins are kept when no session runs, though they show only while the program is
paused. They follow their line as you edit above it, are saved with the
project's breakpoints, and come back on their line when the file opens again.

### Filtering Variables

The **Filter** field beside the Variables heading narrows each scope to the
variables whose name contains what you type, ignoring case: `id` keeps `id`,
`userId` and `ID_PREFIX`. Rows that arrive later, such as the next page of a
scope, are filtered as they come. Watches are never filtered. In the field, Esc
clears it and Down moves into the Variables tree.

### Long lists and arrays

A list or array opens 100 elements at a time in Variables and Watches; the last
row reads *Show N more… (M remaining)*. Once a list or array with more than
100 elements is open, its right-click menu has **Go to Index…**
(`debug.goToSelectedIndex`), which asks for
an index from 0 to the last one and shows the elements from there, still 100 at
a time. The index can be written `250`, `[250]`, `1_000` or `1,000`. Go to
Index 0 goes back to the start. While you look at a part of a list this way,
its other children, such as a Java list's fields, are left out.

### Hexadecimal values

**Debug: Show Numbers as Hexadecimal** (`debug.toggleHex`), also in
**Run ▸ Debugger** and as a check item in the Variables tree's right-click
menu, shows
integer values in hexadecimal in Variables, watches, the hover popup and inline
values, so `255` reads `0xff`. Run it again to go back to decimal. The values
are fetched again at once, and the switch holds for later sessions until you
turn it off or quit Editora. Switching does not mark every number as
[changed](#inspecting-values).

The debugger formats the numbers: the Java and Python debuggers do,
JavaScript's does not, so a JavaScript program's numbers stay decimal. CodeLLDB
and Delve ignore it too; [Show Value As](#show-value-as) works with every
debugger.

### Show Value As

Right-click a whole number in Variables or a watch and choose **Show Value As ▸
Decimal**, **Hexadecimal**, **Binary**, **Octal** or **Character** to see that
one value that way, while the others stay as they are. **As the Debugger Shows
It** goes back.

- A negative number shows as its two's complement for its type: `-42` as an
  `int` is `0xffffffd6`. A `char` shows its code.
- Chosen on an array or an object, it applies to the numbers inside, except
  one with its own choice.
- The choice holds at the next stop and in the next session, until the window
  closes.
- **Copy Value** copies what is shown.
- On a value that is not a number, the submenu is greyed out and says why.

It works with every debugger. GDB and Delve don't give a value's type, so with
them a negative number keeps its sign, such as `-0x2a`.

### Marking objects

**Mark Object…**, in the right-click menu of a Variables, watch or
[evaluate result](#evaluating-expressions) row that shows an object, gives
that object a label of your own, as IntelliJ IDEA's Mark Object does. The
prompt starts with the row's name; type another, of up to 40 characters, and
press Enter. The label then shows in brackets before the object's value
wherever that object appears in the session: in Variables, watches, evaluate
results, the value popup and [Debug History](/docs/debugging-threads#debug-history). So when the same
object turns up in another variable, a field or a collection, you can tell it
is the one you marked. On a marked row the menu has **Edit Mark…** and
**Unmark Object**, and once anything is marked, **Unmark All Objects**. **Debug:
Mark Selected Object…** (`debug.markSelectedObject`) and **Debug: Unmark
Selected Object** (`debug.unmarkSelectedObject`) do it for the selected row.

![Shelf.java paused on line 48 in checkout, and the Debug window's Variables below: the watch items.get(0) and the local item both read [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "The object marked as pencil, recognised in a watch and a variable.")

An object is recognised by the identity its debugger shows for it, so Mark
Object is offered where the debugger shows one: Java objects (`Item@11`),
Python objects with an address (`<Box object at 0x7f…>`), and pointers in
native code, such as C and C++. The JavaScript debugger shows no identity for
an object, so JavaScript and TypeScript objects can't be marked, and neither
can a number or a string.

Marks belong to the debug session. They stay after Stop, so Debug History
still shows them, and are cleared when the program is debugged again, since an
object of one run is not the same object in the next. A label only shows the
object; it can't be used in an expression. IntelliJ IDEA's *Referring
Objects* is not offered: the Java debugger has no way to find which objects
refer to another.

### Viewing a string as JSON, XML or text

**View As ▸ JSON**, **View As ▸ XML** and **View As ▸ Text**, in the
right-click menu of a Variables, watch or evaluate result row that holds a
string, open the string's whole text in a read-only tab, so you can fold,
search and copy it. JSON and XML are laid out and highlighted; Text opens it as
it is. The tab is named after the row, such as *order (JSON)*. A string that
isn't valid JSON or XML opens as text, and the status line says why, such as
*Not valid JSON, so shown as text: …*. The three are also
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` and
`debug.viewSelectedAsText`, for the selected row.

![A read-only tab named order (JSON) showing the string laid out as indented JSON, with lines, sku, qty and total, and the Debug window below with Variables filtered to order, whose row reads '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "A JavaScript string opened with View As ▸ JSON.")

The text is the string's own, with the quotes and escapes the debugger shows
taken off, and it is fetched again whole while the program is paused, so a long
string that a row cuts short (JavaScript shows about 1,000 characters) opens
complete. At an earlier stop in Debug History, it opens what that stop kept.
XML is read without its DTD and without loading anything outside the text.

### Viewing a collection as a table

**View as Table** (`debug.viewSelectedAsTable`), in the right-click menu of a
Variables, watch or evaluate result row that holds a list, array, slice, set
or map, opens the collection in
a window of its own, as IntelliJ IDEA and Visual Studio do: a row for each
element and a column for each of its fields, so a list of orders reads as a
table of their ids, customers and totals. The first column is the element's
index, or a map's key; an element with no fields, such as a number, shows its
value. The debugger's own rows under a collection, such as Python's *special
variables* or an array's `length`, are left out.

- Click a column's heading to sort by it. Numbers sort by value, so `10` comes
  after `9`.
- The **Filter rows** field keeps the rows that mention what you type in any
  cell.
- **Copy** (Ctrl+C) puts the selected rows, or every row shown, on the
  clipboard as tab-separated text, ready to paste into a spreadsheet.
- **Open as CSV** (`debug.openTableAsCsv`) opens the rows shown in a
  [CSV](/docs/csv) tab.
- **Refresh** (`debug.refreshTable`) evaluates the collection again at the
  current stop and shows what it holds now; it needs the program paused.

The table keeps the values of the stop it was opened at, and its note says so,
such as *12 elements, as at this stop*, so you can step on and compare. A large
collection shows its first 1,000 elements, and the note says how many there
are. Each collection opens its own window. [Type renderers](#type-renderers)
apply to the cells. Checked with Python, Java and Go.

#### DataFrames and numpy arrays

In a Python program, the row is named **View as DataFrame** on a pandas
DataFrame or Series, and **View as Array** on a numpy array, as PyCharm's data
viewer does. It opens the data's rows, not the object's attributes:

- Columns keep their names, and hovering a column's heading shows its dtype.
  The heading of the window says the kind and the shape.
- A Series, or an array of one dimension, is a single column of values. A
  structured array's fields are its columns.
- An array of more dimensions is laid out as rows of its last one, each row
  named by the indexes before it, such as `(1, 2)`.
- The first 1,000 rows show; **Load More** brings the next 1,000.

Filter, sort, Copy and Open as CSV work as for any table, and Refresh reads
the first rows again while the program is paused.

### Type renderers

A type renderer chooses how the debugger shows a value of one type, as IntelliJ
IDEA's type renderers and Visual Studio's natvis do: a `Money` as `12.50 EUR`
rather than `Money@1f3a`, and, when unfolded, the fields or expressions that
matter instead of every field. The debugger's own children stay under a last
row, **[Raw View]**.

Right-click a value in Variables and choose **Customize Rendering…**
(`debug.customizeSelectedRendering`) to make one for that value's type, or to change the one it has. The form has:

- **Type:** the type's name, filled in from the row, such as `com.shop.Money`
  or `Money`.
- **Language:** the debugged language it applies to, or **Any language**.
- **Value:** an expression for the value shown on the row, such as
  `this.amount + " " + this.currency`. Empty keeps the debugger's own.
- **Children:** one `name = expression` per line, such as
  `owner = this.owner.name`. Empty keeps the debugger's own children.
- **Enabled**, to keep a renderer without using it.

Expressions are written in the debugged program's language and evaluated where
it stopped, with `this` (or `self`) for the value. A value of a subclass has its
own type, so a renderer for `Item` does not apply to a `SpecialItem`. A value
or child that can't be evaluated keeps the debugger's value, or shows its
message.

Renderers are listed under **Settings → Debugging → Type renderers**, where
**Add…**, **Edit…** and **Remove** manage them. They apply in Variables,
[watches](#watches), the [Evaluate window](#the-evaluate-window), the hover
popup and [View as Table](#viewing-a-collection-as-a-table). A watch or
evaluation whose expression calls a method or assigns is not evaluated a second
time for its renderer, so it never runs twice. Setting the value of a
renderer's child assigns to its expression.

**Mute Type Renderers** (`debug.muteRenderers`), in the Variables tree's
right-click menu and **Run ▸ Debugger**, shows every value as the debugger gives
it; run it again to turn the renderers back on. Checked with Java, Python and
Go.
