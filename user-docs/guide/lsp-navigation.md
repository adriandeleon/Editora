---
title: "Navigating & reading code"
description: "Go to definition, references, symbols, call and type hierarchy, hover, signature help, inlay hints, code lenses and diagnostics from a language server."
category: Code intelligence
order: 3
---

What a [language server](/docs/lsp) adds for finding your way through code and reading it.

## Navigation

| Feature | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Go to definition | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Peek definition | `lsp.peekDefinition` | (palette) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Go to definition in a split | `lsp.gotoDefinitionInSplit` | (palette) | — |
| Go to implementation | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Go to type definition | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Go to declaration | `lsp.gotoDeclaration` | (palette) | — |
| Find references | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Go to Symbol in Workspace | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Call hierarchy | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Type hierarchy | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Next / previous problem | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Show problem at caret | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

The **Emacs key** column is the default Emacs keymap; **Other keymaps** gives
the chords the CUA, Sublime Text, VS Code and IntelliJ IDEA keymaps bind (— where
none does). On macOS those mostly use ⌘ for Ctrl; the
[keybindings reference](/keybindings) lists every keymap.

![Shelf.java with the caret on discountFor and the References tool window below: 2 references to discountFor in 2 files, one in Shelf.java at 48:41 with its line, and one in ShelfTest.java](/screenshots/docs/lsp-references.png "Find references in a Java project, grouped by file.")

In the References and Hierarchy tool windows a row's right-click menu (or the
Menu key, Shift+F10) has Open and Copy, and the Copy key copies the selected row;
the commands are References: Open Reference / Copy Line
(`references.openSelected`, `references.copySelected`) and Hierarchy: Open
Declaration / Copy Name (`hierarchy.openSelected`, `hierarchy.copySelected`).

The goto, references and hover commands are also in the editor right-click menu
while a server is active, under a single **LSP** submenu, and you can
**Ctrl/Cmd-click** a symbol to jump to its definition. **Go to Implementation**
and **Go to Type Definition** join that menu only when the server
supports them, so it never offers a dead entry. **Go to Super Method** (Navigate
menu, and this submenu for Java) jumps from anywhere in a method, its `@Override`
and Javadoc included, to the method it overrides or implements. That includes an
anonymous class's method, wherever the class is written: in a method, a field, an
initializer or an enum constant. The type hierarchy fills in what the server
misses, so an interface's default method and a method two interfaces declare both
have somewhere to go; of two where one overrides the other, the nearer one is
offered. A static or private method, or another overload, has no super method. In
a lambda it goes to the functional interface's method, in a constructor to the
super constructor it calls (through `this(...)` too), and from a class to its
supertypes, the superclass first and each named by its type (never
`java.lang.Object`, as in IntelliJ). On an anonymous class itself (its header,
from the type's name to its `{`, or a field in it) it opens the type the class
instantiates, also for a nested type written with `<>`, such as
`new Outer.Mid.Sink<>() {…}` or an imported `Map.Entry`. A comment right above a
method, Javadoc or `//`, counts as the method's. Several targets open a picker,
and it works the same in a library source tab.

The submenu does not change which actions a server contributes. A
fully-featured server offers up to eight. Grouping them keeps cut, copy, paste
and the spelling suggestions near the top of the menu, and labels entries such
as "Go to Definition" as coming from the language server.

When an implementation lives in the JDK or a dependency, Go to Implementation
lists every implementation in a picker, each with its package and a nested
class by its own name (`AbstractList.SubList`), and opens the one you choose as
read-only source.

**Find references** and Go to Implementation list multiple results in a browsable
**References** tool window (`tool.references`), grouped by file with a line and
preview; a single result jumps straight there. When the file has an open tab,
the preview is the reference's line with the editor's syntax highlighting, in
the active editor color theme; for a file with no tab the line is read from disk
in the background and filled in a moment later. Each file's header names its
folder, so two `Main.java` in different packages can be told apart, the summary
names what was searched ("5 references to area in 4 files"), and a reference
that writes the symbol (an assignment, `+=`, `++`) is marked **(write)**. The
declaration itself is not listed, so Find References on an unused symbol says
there are none. A request that fails or times out says so instead of "No
references".

**Go to Symbol in Workspace** opens a live search over every symbol in the
project, methods included, with JDK and library types after the project's own,
labelled with their module or jar. Where the server sends its matches as it finds
them (Pyright does), the list fills in while the search is still running, and the
row you moved to stays selected. With a Java server running,
[Search Everywhere](/docs/navigation#search-everywhere) lists those library
classes too, in the same order. Where no server is running, Editora's own
[project symbol index](/docs/code-navigation#go-to-symbol-in-project) answers the
same question.

**Peek Definition** shows the definition over the editor instead of taking you
to it, leaving your place, scroll position and tab count where they were; Enter
commits to the real jump. **Go to Definition in a Split** puts the definition in
a new editor group beside the code that referenced it. Both are covered in
[Code navigation](/docs/code-navigation).

**Definitions inside libraries work too.** A Java definition that lives in the
JDK or a dependency is fetched from the server and opened in a read-only,
highlighted tab on the declaration, not the start of its Javadoc. Inside that
tab the language server keeps working: Go to Definition, hover, Find References
(which finds your project's calls), Go to Implementation, Type Definition and
Declaration, Peek Definition and both hierarchies, onward into another library
class or back into your own code. Peek Definition on a library member shows its
source in the peek window rather than opening a tab.

**Call and type hierarchy** open in a **Hierarchy** tool window. Call hierarchy
shows who calls the method under the caret, or what it calls (flip with the
Callers / Callees toggle); a member called more than once is one row with its
count, as in `append(String) ×2`. Type hierarchy shows a type's supertypes and
subtypes, and on an interface it opens on the subtypes, its implementations.
Each level is fetched from the server as you expand it, and Enter or a
double-click jumps to any entry, a JDK or library one included.

**Next Problem** and **Previous Problem** move the caret to the file's next or
previous error, wrapping at the end (its warnings when it has no errors), and say
what it is; **Show Problem at Caret** says the problem under the caret, or the
worst one on its line. In a log file they step through its warnings and errors
instead (see [the log viewer](/docs/log-viewer)). The CUA and Sublime keymaps
bind them to F8 and Shift+F8, like VS Code.

## Reading the code

| Feature | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Hover docs | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Signature help | `lsp.signatureHelp` | `C-c l s` (also automatic) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Toggle inlay hints | `view.toggleInlayHints` | (palette) | — |
| Toggle code lenses | `view.toggleCodeLens` | (palette) | — |

**Hover docs** open in a popup at the caret. Long documentation, such as the
man page bash-language-server shows for a command like `ls`, scrolls inside a
popup no taller than part of the window. **Page Down** and **Page Up** scroll it
from the keyboard (and `C-v` / `M-v` in the Emacs keymap); Escape closes it. A
man page gets its full 80 columns.

![A hover popup over discountFor in Shelf.java showing the signature Discount com.example.shelf.Pricing.discountFor(Item item), its Javadoc and its parameter](/screenshots/docs/lsp-hover.png "Hover docs: the signature and Javadoc at the caret.")

**Signature help** pops the server's overload list when you type `(` or `,` in a
call: the active signature with the current parameter highlighted, an *n/m*
overload counter, and the signature's documentation (for Java, the method's
Javadoc, led by the current parameter's own `@param` text). It follows your typing as
arguments are entered, stays open across multiline calls, and lets you move
between overloads with `lsp.nextSignature` and `lsp.previousSignature`. It
closes when the caret leaves the call, on Escape, or on scroll. Finished
zero-argument calls and method references do not open an irrelevant signature
popup.

**Inlay hints** are the server's parameter-name and inferred-type annotations,
drawn in grey italics inline, at the position they describe. They are **off by
default**; turn them on in the **Language server features** card of Settings →
Code Completion or with `Toggle Inlay Hints`. A hint keeps the space the server
asks for, so a lambda's type reads `String s ->`. Hovering a hint shows what the
server says of it (rust-analyzer and the TypeScript server explain a type
there), and Ctrl-click (Cmd-click on macOS) on a hint whose type the server
locates goes to that type's definition. A hint the server can write into the
code (rust-analyzer's `: i32` after a `let`, basedpyright's type annotations)
says so when hovered: double-click it and it becomes text, as one undo step. By
default a parameter-name hint
appears only where the argument is a literal; **LSP: Set Inlay Hint Filter**
(`lsp.setInlayHintMode`) switches between that and hints on all arguments. Type hints are never filtered; in Java
they show the inferred type of a `var` and of a lambda's parameters. Arguments
named only by number (`List.of(e1: 1, e2: 2)`) get no hint. They cost nothing
while off. Not every server gives them; Pyright, for one, does not. Turning inlay
hints on in such a file says so in the status bar (*Inlay hints are on, but
Pyright gives none for this file.*), and **Set Inlay Hint Filter** says there is
nothing to filter instead of opening its list. Turning on **View: Toggle
Semantic Highlighting** (`view.toggleSemanticHighlight`) gives the same notice
when the file's server sends no semantic tokens, and the file keeps its grammar
colours.

**Code lenses** are the server's reference and implementation counts, drawn
after a declaration (`3 references`, `2 implementations`). A lens lights up
under the pointer, and a click opens what it counts. A references lens always
opens the **References** tool window with its first row selected, also for a
single reference and for `0 references`, which shows the empty list. An
implementations lens runs Go to Implementation. When a declaration has more
than one lens, a short list asks which one. They are **off by default**,
because each count is a search on the server; turn them on in Settings → Code
Completion ("Code lenses") or with `view.toggleCodeLens` (**View: Toggle Code
Lenses**). Turning them on in a file whose server gives none, such as a Python
file under Pyright, says so in the status bar.

**Occurrence highlighting** needs no command: rest the caret on a symbol and
every occurrence in the file gets a subtle wash, with writes (assignments) shaded
warmer than reads. It is semantic rather than textual, so a local `x` does not
light up an unrelated field `x`, and it clears the moment the caret moves.

**Diagnostics** appear as inline squiggles, in the **Problems** tool window
(`M-8`), and as marks on the minimap and scrollbar. A hint (ShellCheck's
"style" level, for example) is drawn as a faint dotted line rather than a full
squiggle, code the server marks as unused, such as a variable nothing reads,
is drawn faded, and a call the server marks as deprecated is struck through.
Those unused and deprecated marks are not listed in the Problems window or
counted by the problem counter.

![Shelf.java with a red squiggle under a type error on line 44, a red marker in the gutter, the problem counter at the top right of the editor reading 1, and the Problems tool window below: 1 problem in 1 file, grouped under Java and Shelf.java](/screenshots/docs/lsp-problems.png "Diagnostics: a squiggle in the editor, a counter at the top right, and the Problems window with the list.")

The **problem counter** at the top right of the editor shows the file's errors
and warnings, and a muted count of notes (information and hints, such as
ShellCheck's quoting advice). The green check means the server found no
problems at all. Until the server has
checked the file it says **Analyzing…** (for Java, until the project has loaded,
and again after a restart), and **Not checked** when the file's project did not
import. Its arrows go to the previous and next problem in that
file, notes included, and clicking the counts shows or hides Problems. While
the Problems window is open, its arrows and **Next Problem** / **Previous
Problem** select the problem they reach there too, and the focus stays in the
editor. It hides when the code
pane is narrower than 520 pixels. When the caret rests on a line where the
server can **fix an error**, a red **lightbulb** with a `!` appears in the
gutter; an amber one marks other quick actions, a warning's fixes included.
Click it for the list **Code Actions** (`C-c l a` in Emacs, `Ctrl+.` in the
other keymaps, also `Alt+Enter` in IntelliJ) shows, for its own line.
Refactorings, source actions and Add Javadoc, which a server offers almost
everywhere, light no bulb, and the bulb goes as soon as you edit its line. In a
split it shows only in the view you are typing in; a tab you come back to keeps
it; and its colours come from the editor theme (in Summer Dark, Navy Dark, Fall
Dark and Blacky, whose accent is the bookmark's yellow, the quick-action bulb takes
the text colour). Both
can be turned off in Settings → Code Completion → Language server features.
**Completion** is merged into
the [autocomplete](/docs/languages#autocomplete) popup, which keeps every row the
server sends (`os.` in Python lists all of the module's members). When the
server has not answered after 300 ms, as Pyright may not on a very large file,
the popup shows the rows Editora has without it, with **Waiting for Pyright…**
(or the name of the file's server) under them, and the server's answer replaces
them when it comes. The **Structure**
tool window builds its outline from the server's document symbols, with real
kinds, per-kind icons and method signatures. A server that lists its symbols
flat, as bash-language-server does, has them nested under the function that
contains them, and a variable assigned several times in one scope is listed
once. In a `pom.xml` the outline names what the XML server lists only by
element: a `dependency`, `plugin`, `exclusion` or `extension` by its
`groupId:artifactId`, and a `profile`, `execution`, `repository` or
`pluginRepository` by its `id`, so five "dependency" rows become a list you can
pick from.

Each row in the Problems window ends with the rule's code when the server gives
one, for example `[SC2086]` (but not jdtls's numeric problem ids, which link
nowhere). Right-click a row for **Open Rule Documentation**,
which opens the rule's page (ShellCheck links every code to its wiki), and
**Copy Code**, which puts the code on the clipboard.

Java completion reacts immediately after member access and begins identifier
completion after a short pause. Its documentation popup shows the item's Javadoc;
the **Excluded types** in the Language server features card (vscode-java's list,
`sun.*`, `com.sun.*`, `jdk.*` and the like, plus `java.awt.*` by default) are not
offered, imported or listed by Go to Symbol and Search Everywhere; JUnit and Mockito
statics such as `assertEquals` and `mock` are offered without an import, which
is then added; and in an argument or assignment it also offers a call chain that
gives the expected type, such as `Collectors.toList()` inside `collect(`. The
list matches what you type against the name, not the parameter list. Enter and Tab accept the selected item without
also inserting a newline or indentation; complete result lists filter locally,
and obsolete requests are cancelled as you continue typing. Overloads remain
distinct, commit characters and server ranges are honored, and method
completion reuses parentheses already in the file before requesting signature
help. Auto-imports can safely follow continued typing and remain grouped with
the completion for undo and redo; an answer that can no longer be rebased is
dropped instead of touching newer text.

**Smart Type completion** (Edit → Smart Type Completion; Ctrl+Shift+Space in the
IntelliJ keymaps) opens the list with only what fits the type the code expects
at the caret, and the status bar names that type. Editora reads the type from:

- a declaration (`String s = `);
- an assignment, using the type the name was declared with;
- `return`, using the method's return type;
- a condition (`if (`, `while (`, after `&&`, `||` or `!`), which expects
  `boolean`;
- a call's argument, using the parameter that signature help shows, in every
  overload the call could be: `System.out.println(` offers an `int` as well as a
  `char[]`, and the status bar names the other types.

A generic method's type variable takes the type the line declares, matched
against the method's return type: `List<String> l = List.of(` expects a `String`,
and `String[] a = names.toArray(` a `String[]`. Inside another call's argument
(`names.contains(requireNonNull(`) it is left open.

The list keeps the fields, variables and methods of a fitting type, `null` for
an object, and `true` and `false` for a boolean. After `new`, it keeps the
classes that implement the type (`ArrayList` for a `List`). A class of your own
that implements or extends the expected type stays too, because jdtls ranks it
as a match. Where the code expects no particular type, the full list opens and
the status bar says so.

**Inline suggestions** (ghost text) come from a server that offers them, such as
the Copilot language server (LSP 3.18 `textDocument/inlineCompletion`). After a
short pause in typing, the server's suggestion appears in muted text at the
caret; one that spans several lines shows its other lines below the caret's line,
over the lines there, until it is accepted or dismissed. Nothing of it is in the
file until you accept it: saving, undo and the problems are not touched.

| Action | Command | Key |
| --- | --- | --- |
| Accept the suggestion | — | Tab |
| Dismiss it | — | Escape |
| Accept its next word | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Next / previous suggestion | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Ask now | `edit.inlineCompletion` | VS Code keymaps: Alt+\ |
| Turn them on or off | `view.toggleInlineCompletion` | (palette) |

Tab accepts only while a suggestion shows; otherwise it indents, expands a
snippet or takes the completion list's row as before. With the completion list
open, its row is sent along and the list keeps Tab and Enter. Text you type that
matches the suggestion keeps the rest showing; anything else drops it, and each
keystroke cancels the request on its way. An accepted suggestion replaces the text
the server says it rewrites (an auto-closed `)`, drawn over while the ghost
shows), expands as a snippet when it is one, and then runs the server's
follow-up command. In Vim mode it shows in insert mode only. Turn it off with
**Inline suggestions (ghost text) from the language server** in Settings → Code
Completion; while a server of the file offers them, they replace the
[AI inline completion](/docs/ai) there.

The Problems window has an **Open files / Whole project** selector
(`lsp.toggleProjectProblems`), plus a **Build Project** command
(`lsp.buildWorkspace`) that recompiles the Java project and fills it; it says
when the build found errors. With **Open files** selected, problems come only
from files you have open, so a compile error in a file you haven't touched is
not listed. Open files is the default, so the window lists more only when you ask
for it. With **Whole project** selected, saving a Java file runs a quiet
incremental build, so an error in a closed file clears once its cause is fixed.
With Open files, the same build runs when another file of the project is open, in
this window or another one on the same project, so
a file calling a method you just renamed elsewhere shows the error at once.

For Python, **Whole project** has Pyright check every Python file of the
project, opened or not, which can take a while on a large one; **Open files**
has it check only the open ones. **Build Project** on a Python file switches
Problems to Whole project and says so in the status bar.

A language server that reports its whole project on request (LSP's workspace
diagnostics, offered by servers such as basedpyright, vtsls and Roslyn) fills
**Whole project** the same way: the files are listed as the server checks them,
a save asks again for what it changed, and **Build Project** on one of its files
asks it afresh. An open file keeps the problems the server gives for its current
text. At most 5,000 files with problems are listed per server.

Problems of the project rather than of a file, such as a JDK version the build
expects and the machine does not have, are reported after a Maven or Gradle
project is imported: said in the status line, and listed in Problems in either
scope.
