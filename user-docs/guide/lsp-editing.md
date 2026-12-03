---
title: "Changing code with a server"
description: "Code actions, quick fixes, rename with a preview, Java refactorings, formatting, and the server's folding and selection ranges."
category: Code intelligence
order: 4
---

What a [language server](/docs/lsp) adds for changing code.

## Changing the code

| Feature | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Code actions / quick fixes | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Generate (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refactor This (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Undo Last Refactoring | `lsp.undoRefactoring` | `C-c l u` | — |
| Rename symbol | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Format Document (or the selection) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Organize imports | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Clean Up File (Java) | `lsp.cleanUp` | (palette) | — |
| Smart Type completion (Java) | `lsp.smartTypeCompletion` | (palette) | IntelliJ: Ctrl+Shift+Space |
| Copy fully qualified name | `lsp.copyQualifiedName` | (palette) | IntelliJ: Ctrl+Alt+Shift+C |
| Reload project configuration | `lsp.reloadProject` | (palette) | — |
| Re-indent as you type | `view.toggleOnTypeFormatting` | (palette) | — |
| Add imports for pasted Java | `view.togglePasteImports` | (palette) | — |
| Smart semicolon placement | `view.toggleSmartSemicolon` | (palette) | — |

**Code actions** ask the server what it can do at the caret or selection: quick
fixes for the diagnostics there, assists, and extract and inline refactorings.
The list **opens at the caret**, where you are looking, with the fixes first,
then assists, refactorings and source actions, each row labelled **Fix**,
**Assist**, **Refactor** or **Generate** in words, and a title the server offers twice listed
once. The fixes for a line's problem are offered from anywhere on that line, not
only on the squiggle. Typing narrows the list to titles containing what you type
(Backspace widens it again) instead of editing the code behind it; arrow keys or
`C-n` / `C-p` move, Enter applies, Escape or `C-g` dismisses. Every action shape is supported, including a server-side command whose
edits
arrive back over `workspace/applyEdit`. An edit to the open file is one undo
step; one that changes other files is applied and saved as one
[refactoring](/docs/java#java-refactorings-that-ask-a-question), undone together. `Ctrl-.` / `Cmd-.` is bound in the VS Code, CUA, Sublime and IntelliJ
keymaps, and `C-c l a` in the Emacs keymap; the command is in the palette and
the right-click menu in every keymap.

**Organize Imports** works the way the file's server does it: jdtls's own
request, Pyright's organize-imports command, or the server's organize-imports
code action. If the server has none of these, the status bar says so. On a
Python file **Format Document** uses Ruff or Black; see
[Formatting Python](/docs/python#formatting-python). Pyright offers no quick fixes of its
own, so on a Python file Editora adds **Import**, **Remove unused import** and
**Ignore on this line**; see [Python quick fixes](/docs/python#python-quick-fixes).

A multi-file edit is applied **completely or not at all**. An action that would
delete a folder or replace an existing file asks first and names the paths, and
whatever an edit deletes or replaces is copied to
[local file history](/docs/local-history) beforehand (text
files of up to 5 MB, while Local History is on). If Editora
is interrupted in the middle of an edit that moves or deletes files, the next
time the project is opened an **Interrupted Refactoring** dialog offers to put
the files back.

![Shelf.java with the caret on a line whose type is wrong and the code actions list open at the caret: two Fix rows, Change type of label to double and Change type of total to String, then an Assist row, Add final modifier for label, each labelled in words](/screenshots/docs/lsp-code-actions.png "Code actions open at the caret: fixes first, then assists and refactorings.")

**Java code generation** has its own list, **Generate…** (`lsp.generate`,
Alt+Insert in the IntelliJ keymap): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** and **Override/Implement Methods**
(`lsp.overrideMethods`, Ctrl+O in the IntelliJ keymap). For Java they are not
repeated in the quick-fix list. Each opens a checkbox list so you choose which
fields or methods to include, with Space to toggle and Enter to generate;
hashCode() and equals() starts with every field ticked, and Enter with nothing
ticked says so. Delegate Methods asks for the field to delegate to first, then
lists that field's methods. The server offers these only when the editor
declares that it can drive the picker, and Editora does.

![The Generate… list over Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… and Generate Delegate Methods…, each labelled Generate](/screenshots/docs/lsp-generate.png "Generate… on a Java class.")

**Refactorings have commands of their own**, in the **Code ▸ Refactor** submenu
and the palette: **Refactor This…** (`lsp.refactorThis`) lists the ones at the
caret, and **Extract Variable**, **Extract Constant**, **Extract Field**,
**Extract Method**, **Introduce Parameter**, **Inline**, **Move…** and **Change
Signature…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) each run the one jdtls offers there.

The extract refactorings work **at a bare caret**: with nothing selected Editora
asks the server which expressions are there and lets you pick one when there are
several. Extract to Field and Convert Local to Field ask where to initialize the
field when there is a choice. After an extraction, **Rename opens on the name the
server picked** (`d`, `getTotal`), so you can name it at once.

Java has three more refactorings that ask a question first (Move, Extract
Interface and Change Signature): see
[Java refactorings that ask a question](/docs/java#java-refactorings-that-ask-a-question).

**A refactoring is one change across files.** Every file a refactoring renames,
moves or creates is saved, so the project compiles straight away, and a file it
opened only to edit is saved and its tab closed. Renaming a `.java` file in the
Project tree, or dragging it (or a package folder) into another package, is such a
refactoring too: the class is renamed or its package line changed with it, and
the files that use it are updated; **Undo Move** moves it back the same way.
Dragging several files is one refactoring: **Undo Move** and **Undo Last
Refactoring** each take all of them back, and either one ends the other. Dragging
only files jdtls has nothing to change for, such as a text file, is no
refactoring, so the one before stays undoable. One drag runs at a time: a drop
while one is under way says to drop again when it is done, and Undo Move says to
undo it when it is done. While jdtls is still loading, or
does not answer, Editora asks once before it moves Java files without updating
their package lines. **Undo** in one of those files
offers to undo the refactoring in all of them, and **Undo Last
Refactoring** (`lsp.undoRefactoring`) does that from anywhere, moving renamed
files back and removing created ones. A rename onto a name that is already taken
is reported after it lands, with the way back.

Three commands sit outside the menu: **Organize Imports** sorts and prunes a
file's imports directly (in Java, JavaScript and TypeScript), **Copy Fully Qualified Name** puts the full name of the
symbol at the caret on the clipboard, and **Reload Project Configuration** makes
the server re-read `pom.xml` or `build.gradle`, also from the `pom.xml` tab
itself. A build file you save is picked up on its own, so Reload is rarely
needed. In Java, Organize Imports asks which class an ambiguous name such as
`Date` or `List` means, and so does the **Add all missing imports** quick fix.
The question waits for you: it does not time out while it is open, and goes
away when the server stops (a restart). A second Organize Imports while it is
open says to answer it first, and a save does not organize the file under it.
If the file changes while the question is open, the answer no longer applies and
the status says to run Organize Imports again.
After a failed Gradle import, saving the fixed build file imports the project
again, as **Reload Project Configuration** does from any of its tabs.

**Rename symbol** renames across the whole workspace. The prompt comes pre-filled
with the current name, and the server validates the spot first, so you are told
up front when something cannot be renamed. Renaming a public Java class also
**moves its `.java` file**, and the tab, session state and language server all
follow to the new path. Renaming a `.java` file or a package folder in the
**Project** tree renames the class or package too, so references, `package`
lines and imports follow. `F2` is bound in the VS Code, CUA and Sublime
keymaps, `Shift+F6` in the IntelliJ keymap, and `C-c l r` in the Emacs keymap.

![The Rename Symbol prompt over Shelf.java: a New name field pre-filled with discountFor, the symbol under the caret, with Cancel and OK buttons](/screenshots/docs/lsp-rename.png "Rename symbol: the prompt comes pre-filled, and the server has already checked the spot.")

<a id="rename-preview"></a>A rename that reaches **beyond the file you're looking at** shows you what it
will do first: every affected file, its change count, and where it moves to, with
a tick beside each one so you can leave a file out. The preview also lists any
file or folder the rename **would delete** and any existing file it **would
replace**, each marked as such. A rename confined to the current file applies
straight away, because the result is on screen and one undo away.

**Format Document** reformats the whole file through the server when it advertises
formatting (undoable, palette or right-click menu), including `.json`, `.css` and
`.html` (for HTML, see [Formatting](/docs/html#formatting) on the HTML page:
`<pre>`, `<code>` and `<textarea>` are kept as written, and without the server Editora
formats it itself). With a selection it formats only the selected lines. It tells the server the file's own indentation: the `indent_style` and
`indent_size` from [EditorConfig](/docs/editorconfig) when there are any, else
what the file already uses, not the global tab size. A two-space script stays
two-space. It also passes the file's `trim_trailing_whitespace` and
`insert_final_newline` (or the project's save rules), so the formatted file
already looks the way saving writes it; the XML server adds the final newline
only when asked. In a language whose server supports range formatting, **Tab** also snaps
the current line's indentation to the server's convention.

<a id="format-on-save"></a>**Format on save with the language server** (Settings → LSP, off by default) runs
**Format Document** after each save you make, for every file whose server formats: Go through gopls, Rust,
C and C++, shell scripts through shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform and the
others. The format and your save are one Undo step, and the file is saved again with the format. Auto-save
never formats, and typing while the server answers drops the format rather than saving what you typed.
**LSP: Toggle Format on Save for This Language** (`lsp.toggleFormatOnSaveForLanguage`) leaves the active
file's language out, or takes it back in; the languages left out are the setting *Languages not formatted on
save* (`lspFormatOnSaveOff` in `settings.json`), which the palette edits too. Java,
JavaScript and TypeScript, and Python have format on save of their own, on their cards, which this setting
leaves alone: [Java](/docs/java#java-only-assists),
[JavaScript and TypeScript](/docs/javascript-typescript#actions-on-save) and
[Python](/docs/python#formatting-python).

## Folding and selection

Where a server is running, **code folding comes from the server's own
understanding of the file** instead of brace and indent scanning: an import block
folds as one region, javadoc and block comments fold, and multi-line expressions
nest correctly. [Expand and shrink
selection](/docs/editing#expand-and-shrink-selection) uses the same source, so it
respects strings and comments rather than guessing at brackets.

Both fall back to the built-in behaviour whenever LSP is off, the file is on a
[remote host](/docs/remote) that may not run commands, or the server offers neither, so a file is never less foldable with a server
than without one.
