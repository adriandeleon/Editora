---
title: "Project Map: reading code"
description: "A file's structure on the map, reading code in cards, following definitions, callers and tests, hierarchies, problems and the debugger."
category: Workspace
order: 6
---

Part of the [Project Map](/docs/project-map): what the map shows inside a file, and the cards that read and follow its code.

## File structure

A file whose language the **Structure** tool window can outline (Java, Python,
JavaScript and TypeScript, Go, Kotlin, Markdown headings, Typst, `.http`
requests, Clojure, YAML, Dockerfiles, Makefiles, Maven poms and more) has a
**Structure icon**, three stepped lines, just before its eye. Click it to open a
**structure column** next to the file: its declarations, in the order they are
written, as the Structure tool window lists them.

- A declaration that holds others, such as a class's members or a heading's
  subsections, has its own chevron and opens a further column, like a folder.
- A file with a single top-level class opens that class's members right away.
- Click the icon again, or the column's **×**, to close it.

**Click a declaration** to open a preview card of **only its lines**: its block,
with the doc comment and annotations written above it. Its line numbers are the
file's own, in the amber the editor uses for a narrowed file, and the card
title names the declaration with its parameter types, for example
*App.java › add(int, int)*, so overloads are easy to tell apart. In the card:

- **Open** opens the file narrowed to the declaration's block.
- **Open Narrowed**, in the card's right-click menu, does the same, as the
  Structure tool window's
  [Narrow to fold region](/docs/editing#the-emacs-editing-model) toggle does.

A declaration row's own right-click menu has **Preview**, **Open at
Declaration** and **Open Narrowed**; then the Map's questions about it (Show
References, Callers, Callees, Implementations, Supertypes or Subtypes as Cards,
Go to Type Definition, Go to Super Method, **Show Call Hierarchy**, **Show Type
Hierarchy** and **Symbol Graph**, see [Following the code](#following-the-code));
**In the Editor** ▸; and **Related Test / Subject**, **Declaration History** and
**Show Git History**.

**Usage counts.** A method, class or field row, in the Map's Structure columns
and in a card's, says how many times it is used (*12 uses*, *no uses*), as the
editor's code lens does. The counts come from a language server already running
for the file (the Map never starts one), and they update a moment after you
stop typing. Without a server a row shows no count.

**Override markers.** Once a row's count is known, the same server is asked
whether the method or type overrides or extends something (**↑**) and whether
it is overridden, implemented or extended elsewhere (**↓**), as IntelliJ's
gutter marks them; the arrows sit before the count, and the row's tooltip says
which. Go to Super Method and Show Implementations as Cards in the row's menu
go there. Only methods, functions and types are asked about, the first 40 of a
file.

A declaration card's **‹ ›** buttons, or `Alt+Page Up` / `Alt+Page Down`, show
the previous or next declaration of the same file in the same card. **Show in
Structure**, in the card menu's **Card** ▸ submenu, selects the declaration in
the file's Structure column, opening the column if it is closed.

Several declarations of one file can be open side by side, within the
eight-card limit. The columns and cards follow your edits:

- A card follows its declaration when lines move above it or its signature
  changes. A card whose declaration was removed keeps its last lines and says
  so.
- A file that is open in a tab is read from its unsaved text, using the
  language server's symbols when the Structure tool window has them.
- When a language server is already running for a file's language, the
  Structure columns use its outline even for files you have not opened. The Map
  never starts a server for this, and uses its own outline when none is
  running.
- A closed file is read again when it changes on disk.

Structure columns are included when the map is printed, and they are not
remembered when Editora restarts.

Outlines follow the language's own conventions, here and in the Structure tool
window:

- **Go** files are listed as gopls lists them: methods by receiver
  (`(*Kubelet).Run`) under their type, struct fields, interface methods, and
  constants, a typed one under its type. Parameter lists show as `(…)`.
- **Java** fields are listed, and a Java or Kotlin class whose header wraps onto
  an `extends` or `implements` line still holds its members. Kotlin annotations
  are not listed as types.
- **Gradle Kotlin scripts** (`*.gradle.kts`) list their `plugins`,
  `dependencies` and task blocks.
- A **YAML** key's card shows its whole block or list. **Dockerfiles** are
  outlined by build stage, and a **Makefile** target defined in several branches
  is labelled by line and includes its recipe. One-line members, CSS rules, and
  a `.http` request with its headers and body are listed too.

A structure column reads files up to **4 MB**, so even a very large source file
lists all its declarations, and a declaration card shows its own lines even
past the whole-file card's display limit. A larger file says only its start was
outlined.

### A card's Structure column

**A preview card has a Structure column too.** When the card's file can be
outlined, its title bar has a **Structure** button, before **Notes**. It sticks
the file's declarations beside the card as an indented list, coloured as the
editor colours them.

The column belongs to the card: it works even when the file's row is filtered
or scrolled off the map, moves, zooms and closes with the card, and does not
count toward the eight cards. It always sits on the card's right, so the
declarations read on from the code; opened on a card near the right edge, the
card first steps left to make room for it. It is only as wide as the rows you
can see need, from 200 to 360 pixels, so a long name inside a closed row does
not widen it; opening or closing a row fits it again.

- **Click a declaration**, or press `Enter` on it, to open it in a card of its
  own, right of the column, level with its row and connected to it. When there
  is no room there, the file card steps left to make some.
- **Shift-click** or `Shift+Enter` scrolls the file card to the declaration
  instead and highlights its lines.
- A declaration card follows the Structure column you last opened it from. If
  the file's Structure column on the map is open too, clicking the same
  declaration there moves its card beside that column, with its line from that
  row; clicking it in the card's column brings it back. A pinned card stays
  where it is, and only its line moves.
- From the keyboard, the Structure tool window's key (`Alt+7` in the Emacs and
  IntelliJ keymaps, `⌘7` in IntelliJ on macOS) or **Card** ▸ **Show this
  preview's Structure** in the card's menu opens the column and puts the
  keyboard in it; the same key goes back to the card. The arrows and `C-n`,
  `C-p`, `C-f` and `C-b` move in the column, its right-click menu is a
  declaration row's, and `Escape` or its **×** takes it off.

## Reading code in a card

A code card reads like the editor. It shows the language server's semantic
highlighting and inlay hints, and pins the headers of the class or method you
have scrolled into, as [sticky scroll](/docs/code-navigation#sticky-scroll)
does; each follows its editor setting.

- **The gutter.** Beside each line number a card shows the line's breakpoint,
  bookmark and Git change bar, and a **▶** on a JUnit test or a Java `main`
  method that runs it, as the editor's gutter does. Each column appears only
  when the file has something to show in it, and a declaration card marks the
  file's own lines.
- **Breakpoints.** Click in the breakpoint column to set or remove a
  breakpoint, whether the file is open in a tab or not; a running debug session
  is told at once. *Project Map: Toggle Breakpoint in Card*
  (`projectMap.cardToggleBreakpoint`) and *Run from Card Gutter*
  (`projectMap.cardRun`) do the same at the caret's line.
- **Problems.** While a language server runs for the file, a card underlines
  its errors and warnings as the editor does, and its status line counts them;
  a declaration card shows only its declaration's. Rest the mouse on the text
  to see the problems there and, on a name, its documentation.
- **Moving around.** Your keymap's keys move the card's caret, never the
  editor's. Go to Line (`nav.goToLine`) opens a small bar under the card's
  title, numbered as the file numbers its lines, so a declaration card keeps
  its file's line numbers; the matching bracket and Beginning / End of Defun
  work too.
- **Folding.** A card folds as the editor does, to fit more of a file: the
  gutter has the editor's chevrons (▾ open, ▸ folded; click one to toggle its
  block), and your keymap's Toggle Fold, Fold, Unfold, Fold All and Unfold All
  keys act on the card (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Fold Bodies** (the card menu, or Fold
  All) folds the bodies — a class's methods, a script's functions — and keeps
  the declaration around them open, so what is left is the shape of the code;
  **Unfold All** opens them again. A debugger stop inside a folded body opens
  that fold.
- **Jumping.** In a file card, `Alt+Page Up` / `Alt+Page Down` move the caret
  to the declaration before or after it. Next Problem and Previous Problem
  (`lsp.nextProblem`, `lsp.previousProblem`) go through the card's problems.
  When the caret rests on a name, its other uses in the card are highlighted.
- **Copying.** Your keymap's Copy and Select All keys (`M-w` and `C-x h` in
  Emacs, Ctrl+C and Ctrl+A (⌘C, ⌘A) in the others) work in a card. **Copy** in the card's menu copies the
  selection, or the whole text (**Copy All**) when nothing is selected.

**The card's right-click menu** has, in order:

- Copy, Select All, **Find in Card…** and **Go to Line…**, then **Fold
  Bodies** and **Unfold All** when the card's text folds (a declaration card
  puts **Open Narrowed** first);
- the code questions: **Go to Definition** and **Show References as Cards**, a
  **Navigate** ▸ submenu (Go to Declaration, Go to Type Definition, Show
  Implementations as Cards, Go to Super Method), a **Hierarchy** ▸ submenu
  (Show Callers, Callees, Supertypes and Subtypes as Cards, Show Call
  Hierarchy, Show Type Hierarchy and Symbol Graph), **Quick Documentation** and
  **In the Editor** ▸;
- **Related Test / Subject**, **Dependencies**, a **Git** ▸ submenu
  (Declaration History, Show Git History, Annotate, Copy Permalink), Add
  Bookmark and Add Note;
- a **Card** ▸ submenu (the card's Structure column, Previous and Next
  Declaration, Show in Structure, Pin Card, Move to Free Space).

A row the file's language cannot answer, such as Show Callers in a `pom.xml`,
is greyed, and its tooltip says why.

## Following the code

The editor's code navigation works inside Map cards and answers with cards
beside them, without leaving the Map: Go to Definition (and Peek Definition),
Go to Declaration, Go to Type Definition, Go to Implementation, Go to Super
Method, Find Usages, Call Hierarchy and Type Hierarchy.

- **Ask** by typing your keymap's keys in a card (`lsp.gotoDefinition`,
  `lsp.findReferences` and the rest), from a card's or a declaration row's
  menu, or by `Ctrl`+clicking (`⌘`+click on macOS) a name. With a declaration
  row selected, the same keys ask about that declaration.
- **Answers** are cards, each joined to the card it came from by a labelled
  edge (*definition*, *implements*, *extends*, *calls*…). The keyboard follows a
  definition to its card, and [Back and Forward](/docs/project-map#finding-your-way) step
  between the cards you followed.
- **Quick Documentation** (`lsp.hover`) shows the language server's hover over
  a card. **Keep as Card**, under the documentation, keeps it on the map as a
  Documentation card beside the code, so it stays in sight while you read on;
  the card menu's **Keep Documentation as Card**
  (`projectMap.keepDocumentation`) does the same in one step. One
  Documentation card is open at a time: keeping another name's documentation
  fills it. Escape or its × closes it.
- **Who answers.** A language server that is already running for the language
  answers, even for files with no editor tab, and the editor stays where it
  is. Without one, Go to Definition finds the declarations of that name.
- **One card for a chain of steps.** Like an editor's
  [preview tab](/docs/code-navigation#preview-tabs), a card opened by Go to
  Definition, Declaration, Type Definition or Super Method is a preview, with
  its title in italics. The next Go to from it opens where it stood and
  replaces it, so a chain of steps keeps one card in view. Pin, drag or resize
  a preview to keep it.
- **Into libraries.** In a Java project, a definition, caller or supertype in
  the JDK or a dependency opens that class's source as a card, as the editor's
  library tabs do. It is highlighted, outlined and searchable like any other
  card, and says it is library source; its **Open** opens the editor's library
  tab of that class.
- **In the Editor** ▸, in a card's and a declaration row's menu, runs Go to
  Definition, Find Usages, Go to Implementation, Type Hierarchy and Call
  Hierarchy in the editor instead, at that spot, bringing the editor window
  forward.
- **Go to File and Go to Symbol.** Typed in the Map window, the file finder
  (`file.find` or `nav.gotoFile`; `Ctrl+P` in VS Code, `Ctrl+Shift+N` in IntelliJ, `C-x C-f` in
  Emacs) and Go to Symbol in Workspace (`lsp.gotoSymbol`) open over the Map, and
  what you pick opens as a card there, its name selected. The finder starts in
  the folder of the card you are in, Go to Symbol asks that card's language
  server, and Back returns to the card you came from. Without a language
  server, Go to Symbol starts an `@name` search in the Map instead.

### Callers, references and callees as cards

To see where a declaration is used, right-click it, or a name in a card, and
choose **Show Callers as Cards**, **Show References as Cards**, **Show
Implementations as Cards** or **Show Subtypes as Cards**. **Show Callees as
Cards** (`projectMap.showCallees`, which you can bind to a key) opens a card for
each declaration the function calls, from the language server's call
hierarchy, with the number of call sites on its edge.

- The places found open as cards around it, each joined to it by an edge that
  says how: *calls*, *references*, or *by name*. Each opens at the call or use,
  with the name selected.
- Up to six open (two fewer than ⋯ → **Most Open Cards**), the code nearest the declaration first and tests last, and a
  **+N more** chip on the card holds the rest. When pinned cards leave no room,
  the places left over go under the chip too, and the status line says so.
- Closing the card you asked from closes the cards it opened, except pinned
  ones, and stepping it to another declaration ends its question.
- With no server running, or when it fails or does not answer in time, Editora
  matches the name in the project's files instead: those edges are dashed and
  say *by name*, and the status line says why.

The **+N more** chip opens a list beside the card with **every place**,
grouped by file, each with its line's text; the places that have a card are
marked. Type to filter by file or text, and clear **Tests** to leave out test
files and folders. `Enter` or a double-click opens a place as a card at that
very line. *Project Map: Show All Places* (`projectMap.allPlaces`) opens the
list from the keyboard.

### Tests, history and folders

- **Related Test / Subject**, in a file row's and a card's menu, finds the
  file's test, or the class a test tests, and reveals it on the Map; when there
  are several you pick one.
- **Show Git History** in a card's **Git** ▸ submenu shows the file's log. A
  folder's menu has Git ▸ **Show Git History**, the
  [Git log](/docs/git#git-log) of that folder.
- **Find in Folder…**, in a folder's menu, searches the folder's text on the
  Map (see [Searching the map](/docs/project-map#searching-the-map)); in the Project tree it
  opens [Find in Files](/docs/navigation#find-in-files) on that folder.

## Hierarchies and the Symbol Graph

**Show Call Hierarchy** and **Show Type Hierarchy**, in a card's or a
declaration row's menu, or Call Hierarchy and Type Hierarchy typed there
(`lsp.callHierarchy`, `lsp.typeHierarchy`), open a **tree** beside the card. It
starts with the callers (or, for a type, its subtypes); open a row to see its
own callers, one level at a time, as deep as you want.

- It works with a language server and, for callers, without one by matching
  names.
- A function that calls itself through others is marked *(recursive)* instead
  of repeating forever.
- The **⇄** button (`projectMap.hierarchyFlip`) turns the tree the other way:
  callers ⇄ callees, subtypes ⇄ supertypes.
- `Enter` or a double-click opens that row's declaration as a card, and Back
  returns to where you were; `Escape` closes the tree.

**Symbol Graph** (`projectMap.showSymbolGraph`), in a card's or a declaration
row's menu, opens a card with the method or class in the middle: what calls it
on the left, what it calls on the right, the types it extends or implements
above, and those that extend or implement it below. `Enter` on any of them
moves the graph there (**Show Its Graph**), so you can walk the code;
`Backspace` goes back. Press the middle, or choose **Open as Card**, to open its
card. One Symbol Graph card is open at a time.

## Problems on the map

Files with errors or warnings, and the folders that hold them, are marked on the
map with a red or amber dot and coloured names, as the Problems window lists
them; their tooltip says how many. The **Problems** chip in the filter row
(`projectMap.filterProblems`) highlights them. Next Problem and Previous Problem
(`lsp.nextProblem`, `lsp.previousProblem`) typed on the map step through the
whole project's problems, opening each one's card; typed in a card they go
through that card's problems first.

## Explain with AI

With an [AI provider](/docs/ai) set up, **Explain with AI** in a code card's
menu (`projectMap.explainWithAi`) sends the code the card shows — a whole file,
or one declaration's lines — and the explanation streams into the
Documentation card beside it, titled *Explanation*, with the provider and model
at the end. **Explain Folder with AI** in a folder row's menu
(`projectMap.explainFolderWithAi`) sends the folder's listing and the first
16 KB of its text README (a `README.pdf` or an image is left out) and explains
what the folder is for. Secrets in what is sent are hidden first, as
[AI Actions](/docs/ai#what-leaves-your-machine) do. Without a provider both rows are greyed
out and say why. An encrypted file is never sent.

## Test coverage on the map

While [code coverage](/docs/test-runner#code-coverage) is on and a report is
found, every file and folder of the map that the report speaks of has a thin
stripe along its top edge: green for the share of its lines the tests ran, red
for the rest. A folder adds up the files below it. The tooltip gives the
percentage and the line counts, as the status bar does for the active file. A
card's gutter has the editor's coverage stripe beside its line numbers, faded
as the editor fades it when the file changed after the report. On the selected
row the stripe's "ran" part and the TODO dot are drawn in the row's text colour,
so they still show on the accent. The Map
finds the report's files in the project itself (a JaCoCo report names them by
package), leaving out what `.gitignore` leaves out, and follows a new report.

## TODOs on the map

Files with TODO comments, and the folders that hold them, have a small accent
dot on their icon's top corner; their tooltip says how many. They are the
[TODO window](/docs/todo)'s finds: the Map scans the whole project when it is
shown, and a moment after a file under it is saved, created or deleted it reads
only the files of the folders that changed again. The TODO window, when open,
shows the same answer, and its Refresh scans the whole project again. The **TODOs** chip in the
filter row (`projectMap.filterTodos`) highlights them. Next TODO and Previous
TODO (`todo.next`, `todo.previous`) typed on the map step through the whole
project's TODOs, opening each one's card, and the status line shows the TODO's
line. With TODO highlighting off, the Map marks none.

## Spring beans on the map

In a [Spring Boot](/docs/spring-boot) project, files that declare Spring beans
have a small green dot on their icon's lower-left corner. A file's tooltip names
its beans by stereotype, such as `@Controller OrderController (GET /orders)`.
A folder's tooltip says how many beans it holds. The **Spring** chip in the
filter row (`projectMap.filterSpring`) highlights them. It shows only once the
project has beans.

With **Show dependencies of the selection** on, the files a bean is wired to
count as used, and the files whose beans inject it count as users. Spring wires
by type, so an injected interface's implementation and a class in the same
package count too, with no import.

The beans come from the Spring Boot server's index. The Map asks for them when
it is shown, a moment after a file under it is saved, created or deleted, and
whenever the server says its index of the project changed: once it has read
the project, and after each Java file you save. It asks only a server already
running for the project, so with no Java file of the project open yet, nothing
is marked; the beans appear once one is open and the server has read the
project.

## Following the debugger

When a debug session pauses while the Map window is open, the Map opens the card
of the method it stopped in, marks the line with the editor's amber execution
line and arrow (red on an exception), and shows the **Call Stack** beside it.

- Click a frame there, or press `Enter`, to show it in the debugger; the card
  follows.
- With **Show callers as cards** off, each step replaces the stop card where it
  stood, unless you pinned, moved or resized it.
- The Map pans to the card but leaves the keyboard where it is.
- The methods that called it get cards too, up to four frames of your project:
  each opens beside the card of the method it called, its call marked in grey,
  with an arrow to that card (dashed when library code lies between).
- Every frame's card shows its local variables' values at the ends of its
  lines, as the editor does while paused.
- A card a step leaves behind stays as an *earlier stop*: dimmed, with a
  dashed frame, its line grey and its values as they were then. The latest
  three stay; an older one closes unless you pinned, moved or resized it.
- A resume takes the live marks and values away; earlier stops stay. When the
  session ends (Stop, or the program exits), its earlier stops and callers'
  cards go too.
- Turn the callers' cards off with ⋯ → **Show callers as cards**
  (`projectMap.toggleCallerCards`).
- Turn it all off with ⋯ → **Follow the debugger**
  (`projectMap.toggleFollowDebugger`). Both choices are remembered per
  workspace.

Breakpoints set from a card's gutter are described under
[Reading code in a card](#reading-code-in-a-card).
