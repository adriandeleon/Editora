# Command & keymap subsystem

How keyboard input becomes an action in Editora. Back to [the docs index](../README.md).

Editora is command-driven: every user action is a registered `Command`, dispatched
either from a keybinding or the command palette. The `command/` package is the core,
and `ui/MainController` wires it into a window. The pieces:

- [`command/Command.java`](../../src/main/java/com/editora/command/Command.java) — the unit of action.
- [`command/CommandRegistry.java`](../../src/main/java/com/editora/command/CommandRegistry.java) — the registry every action is looked up in.
- [`command/KeymapManager.java`](../../src/main/java/com/editora/command/KeymapManager.java) — chord sequence → command id.
- [`command/KeyDispatcher.java`](../../src/main/java/com/editora/command/KeyDispatcher.java) — the scene-level key filter that builds chords and dispatches.
- [`command/ChordFormat.java`](../../src/main/java/com/editora/command/ChordFormat.java) — the one formatter that turns a chord into what the user reads.
- [`command/KeybindingEdits.java`](../../src/main/java/com/editora/command/KeybindingEdits.java) — pure logic behind the keybinding editor.

## Command

A `Command` is an `id`, a `title`, and a `run()`. Prefer the title-less factory; it
resolves the title and description from the message catalog lazily, so they follow the
active UI language:

```java
registry.register(Command.of("edit.myThing", this::myThing));
```

`Command.of(id, runnable)` reads `command.<id>` for the title via `Messages.tr`. The
default `description()` reads `command.<id>.desc` and returns `""` when the key is absent
(`tr` returns the key itself on a miss), so dynamically-registered commands without a
catalog entry degrade gracefully. There is also an explicit-title overload
`Command.of(id, title, runnable)`, used for synthetic commands whose title is data rather
than a catalog string (e.g. a saved macro's `macro.run.<slug>`).

## CommandRegistry

A `LinkedHashMap<String, Command>` keyed by id; insertion order is preserved so the palette
lists commands in registration order. `register(command)` adds, `remove(id)` drops (used to
clear stale `macro.run.*` commands on rename/delete), `get(id)` looks up, and `all()` returns
every command (the palette and keybinding editor populate from this).

`run(id)` executes the command and then notifies the **execution listener** — a single
`Consumer<String>` installed via `setExecutionListener`. It fires *after* the command runs, and only for
the outermost run (a command that delegates to another reports what the user invoked). Its counterpart
`setStartListener` fires just *before* an outermost command runs. `MainController` wires both to the macro
coordinator:

```java
registry.setStartListener(macroCoordinator::onCommandStart);
registry.setExecutionListener(macroCoordinator::onCommand);
```

Also around every outermost run: `setRunScope` (reveal the caret after an edit) and `setBoundaryHook`
(close the undo group on both sides, so a command's edit is its own undo step).

## Keyboard macros

[`ui/MacroCoordinator.java`](../../src/main/java/com/editora/ui/MacroCoordinator.java) owns recording and
replay for a window; the pure model is in [`macro/`](../../src/main/java/com/editora/macro).

**A macro is a list of steps** (`MacroStep`): a `command` (an id), `text` (typed characters) or a `key`
(a `MacroKey` token such as `BACK_SPACE`, `S-TAB`, `C-LEFT`). A text or key step also carries its *target*:
the document (the default) or `prompt` — whatever else had the keyboard focus (the find bar, an overlay
prompt, a picker, a tool window).

**Recording** has three sources, in event order:

- *Commands* — the execution listener. `MacroService.onCommand` skips the `macro.*` commands and
  `palette.show`, and skips a command that ran as the **consequence of a recorded key** (Enter in a picker
  running the picked command): replaying the key runs it again, so recording both would run it twice. The
  window opens at a recorded key/text step and closes at the next real key press or mouse press. A saved
  macro's own `macro.run.<id>` *is* a step; the coordinator records it when the run starts.
- *Text and keys* — the `KeyDispatcher`, through [`MacroCapture`](../../src/main/java/com/editora/command/MacroCapture.java).
  It reports typed text (`KEY_TYPED`, input-method commits, and a `C-u N x` self-insert) and every key press
  it leaves to the focused control: an *action key* (`KeyDispatcher.isActionKey` — Enter, Tab, Escape,
  Backspace, Delete, Insert, the arrows, Home/End, Page Up/Down, or any key with Ctrl/Cmd) and a bound chord
  it hands to the focus owner (`C-n` in a list). Enter and Tab are recorded as **keys**, never as the
  control characters they also deliver — a tab character cannot tell Tab from Shift+Tab or replay a snippet
  expansion. The coordinator classifies the event target: the active editor, a prompt, or — for a subtree
  marked `editora.macroOpaque` (the command palette) — nothing, because what happens there ends in a command
  that is recorded instead.
- The start listener is how a **blocking dialog** is noticed: a `runLater` posted before the command only
  runs while the command is still on the stack if the command is spinning a nested event loop (a native
  file chooser, an `Alert`). The keys typed there never reach the window, so recording warns at once.

Escape that reaches the scene unconsumed with the focus in the editor cancels the recording, as does the
`edit.cancel` command when it has nothing else to dismiss. A cancelled or empty recording leaves the
previous macro in place.

**Replay** delivers each step the way it arrived: a command through `registry.run`, text and keys as real
`KEY_TYPED` / `KEY_PRESSED` events — so the editor's key filters (snippet Tab, table navigation, auto-indent,
auto-close, completion accept, multiple carets) see exactly what they saw live. A document step is fired at
the active buffer's focused area; a prompt step at the scene's focus owner. While it fires an event the
coordinator reports `MacroCapture.SYNTHETIC` and the dispatcher ignores the event completely (dispatching it
could run a command; even examining it cleared the flag that swallows the replay chord's own character).

The loop (`MacroCoordinator.Run`) is driven by the `MacroPlayer` cursor — a stack of frames, so a
`macro.run.<id>` step pushes that macro and the outer one resumes afterwards; a macro already on the stack
(a cycle) or a depth over `MacroPlayer.MAX_DEPTH` stops the replay with an error. Before a text/key step the
loop asks `MacroReplay.readiness`: a prompt step waits until the focus has left the editor (and is inside
the overlay card, when one is up — a card takes the focus one turn after it is shown); a document step
waits while an overlay covers the editor. Waiting, and using up the time slice, both yield with
`Platform.runLater`; otherwise the replay is synchronous. Between slices the coordinator reports
`MacroCapture.REPLAYING`: the dispatcher swallows real keys and turns Escape / the cancel chord into
`cancelReplay()`. The whole replay — every pass, every slice — is one undo step
(`EditorBuffer.beginUndoSpan`, which folds the changes into a single history entry; see
`CompletionUndoFactory.RebasableQueue#beginSpan`).

**Storage** is `macros.json` (`MacroStore`, schema v2): macros are keyed by a stable `id`, which is what
`macro.run.<id>` and a key binding use — a rename keeps it, and `MacroIds` gives names in any script a
distinct one. `lastId` names the entry that holds the most recent recording until it is given a name (shown
under the localized "unnamed macro" label); "replay last" falls back to it in a new window or after a
restart.

## KeymapManager

Maps chord sequences to command ids. A named keymap loads from a bundled JSON resource;
user (and plugin) overrides layer on top.

### The five bundled keymaps

The static `AVAILABLE` map (insertion-ordered) is the source of truth for which keymaps exist:

| id | display name |
| --- | --- |
| `emacs` | Emacs (default) |
| `cua` | CUA |
| `sublime` | Sublime Text |
| `vscode` | Visual Studio Code |
| `intellij` | IntelliJ IDEA |

`displayName(id)` returns the display string, or the id itself if unknown. The four non-Emacs
keymaps are non-modal: they only remap chords onto the same command ids, so they fit the flat
resolver and never strand functionality (every command is palette-reachable).

### An unknown keymap name falls back

`Settings.keymap` is user-editable text, so it can name something that is not bundled (`"helix"`, a
typo, a keymap a newer build provides, `null`). `KeymapManager.resolveName(name)` maps any such value
to `KeymapManager.DEFAULT` (`emacs`), and `loadNamed` applies it — so every call site (startup,
`WindowManager.reloadSharedKeymap`, the keybinding editor's `baseBindings`) is covered without its own
check. The setting itself is **not** rewritten. `takeUnknownName()` hands the bad name out exactly
once per value; `WindowManager.reportUnknownKeymap` turns it into a `status.keymap.unknown` error in
the status bar and message log. `activeName()` is the keymap actually in use. (A `"vim"` written before Vim mode existed
was turned into Vim mode over VS Code by the v193→194 settings migration; Vim is a [mode](vim.md), not a keymap.)

### Per-OS `.mac` variants

Each GUI keymap ships a base `<name>.json` (Ctrl-based, Win/Linux) **and** a complete
`<name>.mac.json` (Cmd-based). `loadNamed(name)` prefers the `.mac` variant on macOS when the
resource exists, falling back to the base:

```java
String resource = mac && KeymapManager.class.getResource(macResource) != null
        ? macResource : baseResource;
```

It is a **full replacement**, not a merge, so there's no Ctrl-shadowing or modifier-token-order
bug. Emacs is single-file (`emacs.json`; Control on every platform — no `.mac`). A
package-visible `loadNamed(name, mac)` overload takes an explicit platform flag so tests don't
depend on the host OS.

### Overrides and the UNBIND sentinel

`applyOverrides(Map<String,String>)` layers a chord → id map on top of the loaded keymap. A
blank value is the `KeymapManager.UNBIND` sentinel (`= ""`): instead of binding, it **removes**
that chord, so a user override can suppress a base-keymap default. This is what the keybinding
editor's clear/rebind uses.

### Resolving chords

- `commandFor(sequence)` — the command id bound exactly to a chord sequence, or null.
- `isPrefix(sequence)` — true if some binding starts with `sequence + " "`, i.e. more keys are
  expected (e.g. `C-x` is a prefix of `C-x C-s`).
- `bindings()` — an unmodifiable snapshot **in keymap order** (the JSON file's order, then overrides in
  the order applied). The order is contractual: "the first chord bound to a command" must be the same
  chord on every launch, which `Map.copyOf` did not guarantee.
- `chordFor(commandId)` — the chord to advertise for a command, as raw tokens: the first binding that
  can be typed on this platform (never `Cmd-…` on Windows/Linux), else the first binding.
- `displayChord(commandId)` / `displayChords()` / `display(sequence)` — the same, formatted for the
  reader (below). `displayChords()` is cached until the bindings change.

### Showing a chord: `ChordFormat`

Raw tokens (`C-S-p`) are the keymap's storage format, not something to show a VS Code-keymap user.
`ChordFormat.format(sequence, style)` is the only place a binding is rendered:

| style | used when | `C-S-p` | `C-k C-w` |
| --- | --- | --- | --- |
| `EMACS` | the Emacs keymap is active (any OS) | `C-S-p` | `C-k C-w` |
| `PLATFORM` | any other keymap on Windows/Linux | `Ctrl+Shift+P` | `Ctrl+K Ctrl+W` |
| `MAC` | any other keymap on macOS | `⌃⇧P` (`Cmd-S-p` → `⇧⌘P`) | `⌃K ⌃W` |

macOS glyphs follow Apple's order (⌃ ⌥ ⇧ ⌘), not the token order. **Never print a raw chord or bake
one into a message**: menus, toolbar/tool-window tooltips, the palette and Search Everywhere rows,
the Welcome page, the keybinding editor, the branch popup and the dispatcher's own prefix echo all go
through `KeymapManager.displayChord`/`display`. A status message that names a chord uses
`ui/ChordHint.tr(key, commandId)`, which picks `<key>.chord` (with `{0}`) when the command is bound
and plain `<key>` when it is not.

### Layout-independent aliases

A chord is matched on the **key code plus Shift**, not on the character typed, so a binding on US
punctuation is unreachable where that character lives elsewhere: on ES/DE/IT/PT keyboards `/` is
Shift+7, so `C-/` cannot be typed. Essential commands therefore carry an alias every layout can
reach — in `emacs.json`, `edit.undo` is also `C-x u`, `C-S--` (`C-_`) and `C-S-7`, and `edit.redo` is
also `C-M-S--`; in the GUI keymaps `edit.toggleComment` is also `C-S-7` and `C-divide` (the numpad
slash), with `Cmd-` equivalents in the `.mac` files. When adding a punctuation binding for a command
people cannot work without, add such an alias too (`KeymapsTest` pins the existing ones).

### Chord token format

A keymap JSON value is the command id; the key is a chord sequence built from one or more chord
tokens joined by spaces. A token is produced by `KeyDispatcher.chord()`: modifier prefixes in the
canonical order `C- M- Cmd- S-` followed by the key name. Examples from the bundled keymaps:

```json
"C-x C-s": "file.save",
"C-space":  "edit.setMark",
"Cmd-S-s":  "file.saveAs"
```

Letter keys lowercase; digits as-is; named keys like `space`, `enter`, `tab`, `backspace`,
`left`, `pageup`. Function keys fall through `keyName`'s default branch (`KeyCode.F5` → `"f5"`),
so VSCode/IntelliJ F-key bindings work with no engine change.

### Live switching

There is a **single shared** `KeymapManager` per launch, owned by `WindowManager` and read by
every window's `KeyDispatcher`. Switching the keymap (Settings → Keymaps picker or the
`keymap.select` palette command) sets `Settings.keymap`, persists, then calls
`WindowManager.reloadSharedKeymap()`, which rebuilds the one instance and re-applies overrides:

```java
KeymapLayers.rebuild(keymap, settings.getKeymap(), pluginKeymaps, userOverrides);
// base keymap → user overrides → each enabled plugin's manifest.keymap → the user's bindings again
broadcastSettingsApplied();
```

The user's own bindings are applied last so a plugin cannot take back a chord the user bound; the
user's *unbind* entries are not re-applied, so a plugin may still use a chord the user only freed.
`PluginCoordinator.applyPlugins` ends the same way at startup.

Because every dispatcher reads the same instance, the switch is instant with no restart; a stale
mid-chord prefix in any dispatcher self-cancels on the next key. The broadcast lets each window
refresh chord-derived hints (toolbar tooltips, palette bindings via `CommandPalette.refreshBindings()`,
tool-window tooltips, Welcome shortcut labels) so nothing stays frozen to the old keymap.

## KeyDispatcher

A per-window object installed on the scene as a `KEY_PRESSED` event filter (plus a `KEY_TYPED`
filter, and a `KEY_RELEASED` filter on non-macOS — see the Alt fix below). It translates each key
press into a chord token and resolves it against the shared `KeymapManager`.

### The dispatch loop

`handle(KeyEvent)` builds the token with `chord(event)` (null for a modifier-only press), then
forms the sequence (`pending + " " + token` when a prefix is buffered). With `commandFor`/`isPrefix`:

- a bound chord → consume the event, reset, `registry.run(commandId)`;
- a prefix → consume, buffer it in `pending`, echo `"<seq> -"` via the status listener;
- mid-chord with no continuation → consume, echo `"<seq> is undefined"`, reset;
- a lone unbound key → fall through (so normal typing works).

`pending` is the **multi-key chord buffer** for Emacs-style sequences (`C-x C-s`).

### The prefix hint (which-key)

Each time `pending` starts, grows or ends, the dispatcher tells its prefix listener
(`setPrefixListener`): the sequence so far (`C-x`, then `C-x v`), or `""` when it completed, was
undefined or was cancelled. The window's [`PrefixKeyHint`](../../src/main/java/com/editora/ui/PrefixKeyHint.java)
listens (wired in `MainController.setKeyDispatcher`) and, after `PrefixKeyHint.DELAY` (600 ms) with the
prefix still pending, lists every key that can follow — KBD-14 in Pauta 6.2.0:

- **What it lists** comes from `KeymapManager.continuations(prefix, known)`
  ([`KeymapContinuations`](../../src/main/java/com/editora/command/KeymapContinuations.java), pure): the live
  bindings, user overrides and plugin chords included, one entry per next key, a key that leads further
  (`C-x v`) counted rather than expanded, and a key whose command is not registered left out. Keys sort as
  which-key sorts them, by the key itself with its modifiers ignored, so `f` sits beside `C-f`. Keys are
  written with `KeymapManager.display`, titles come from the registry (without their category, as the menu
  bar shows them, unless two would then read the same).
- **Where**: a node added to the window's scene-root stack (`MainController.installPrefixHint`, from
  `WindowManager.buildWindow`), at the bottom centre and clear of the status bar. It is mouse-transparent and
  takes no focus, so the next key reaches the dispatcher's scene filter exactly as it would without it. It is
  not an `OverlayHost` card: those take the keyboard.
- **When**: a sequence typed faster than the delay never shows it; a prefix that grows while it shows is
  listed at once; it goes when the listener hears `""`. The dispatcher has no prefix timeout, so neither does
  the hint. A keymap switch while it shows lists the new keymap's keys (`SettingsReapply` calls `refresh`).
- **A long list** flows into columns, top to bottom then left to right, as many as the window is wide enough
  for, no taller than `MAX_HEIGHT_SHARE` of the window; what still does not fit ends in an "…and N more" cell
  (`PrefixKeyHint.fit`, pure). The fonts and gaps follow the interface zoom (`app.css` and `UiZoom`).
- **A screen reader** gets the whole list as the card's accessible text (`keyhint.accessible`), and is
  notified when it changes. JavaFX has no live region, so whether it is read out unasked depends on the
  screen reader.

When a press is consumed, `consumedPress` is set so the paired `KEY_TYPED` is swallowed in
`handleTyped` — this matters when a command opens a modal dialog, whose deferred `KEY_TYPED`
would otherwise reach the editor after the dialog closes. That is the **only** reason a typed
character is swallowed: an Option-composed character on macOS (`@ [ ] { } | \ ~` on German and
Spanish layouts) with no handled press behind it is the user typing. `TextInputKeymap` applies the
same rule to plain text fields (`swallowTyped`), adding only that a Command/Control by-product on
macOS is never text.

### `chord()` is public

`KeyDispatcher.chord(KeyEvent)` is `public static` because the keybinding-editor recorder reuses
it to capture a chord in the Settings scene (which has no global dispatcher). It returns tokens in
the canonical `C- M- Cmd- S-` order.

### The macro capture hook

`setMacroCapture(MacroCapture)` connects the dispatcher to the macro coordinator. The idle path costs one
call, `mode()`, per key event. While recording, the dispatcher reports typed text (`isRecordableText`:
printable characters only) and the key presses it leaves to the focused control (`isActionKey`, and bound
chords handed to a focus owner), each with the event target. While a replay fires its own key events the
mode is `SYNTHETIC` and `handle` / `handleTyped` / `handleReleased` return before touching any state;
between the slices of a long replay it is `REPLAYING` and real keys are consumed, Escape and the cancel
chord becoming `cancelReplay()`. See [Keyboard macros](#keyboard-macros).

### `editora.ownsKeys`, text fields, and the editor-context carve-out

A focused component (e.g. a tool window) can opt out of global dispatch by setting the
`editora.ownsKeys` node property. The dispatcher walks the target's ancestor chain
(`ownsKeys(target)`) and, for such a window, leaves only the **editor-context** chords to it — the
caret/text chords it repurposes for local navigation, identified by id prefix in `isEditorContext`
(`nav.*` and `edit.*`). Jump/window/view commands (`M-x`, `M-1`, `M-g`, …) and prefixes (`C-x …`)
stay global so they work even while a tool window is focused.

One exception: an editor-context command the window **runs itself**. A window that declares
`editora.handlesCommands` (`KeyDispatcher.HANDLED_COMMANDS`, a `Predicate<String>` that is handed a
command id and answers whether it ran it) is asked before a one-key editor-context chord is left to
it, and a chord it answers `true` for is consumed. A Project Map card runs `nav.goToLine`,
`nav.matchingBracket`, `nav.relatedFile` and `nav.back` / `nav.forward` on its own text and file this
way: left to the card as a key, Ctrl+G did nothing there, because the card handles the command, not
the key. The predicate must answer `false` for the caret chords the window handles as keys
(`nav.lineDown`), which are then left to it as before. A text field inside the window is not asked
(`runsOwnCommand`): its editing chords are the field's. Nor is the window asked about a key it
claimed (`editora.claimsKeys`, below), which stays a key. Global commands and multi-key chords reach
the same predicate where every command is dispatched, further down in `handle`.

The completion popup and the quick-fix list are different: they float over the *editor*, whose
caret and editing chords must keep working. Marking the area `ownsKeys` took every `nav.*`/`edit.*`
chord off the keymap and left it to RichTextFX's built-ins (`C-a` selected the whole document, `M-f`
typed an `f`). They set `editora.ownsChords` (`KeyDispatcher.OWNED_CHORDS`) instead: a
`Map` of chord token → the command the list stands in for (`C-n`→`nav.lineDown`, `C-p`→`nav.lineUp`,
`C-g`/`escape`→`edit.cancel`). A chord is left to the list only while the keymap binds it to exactly
that command; everything else is dispatched, and the caret move or edit it causes closes or refreshes
the list.

`ownsKeys` only yields editor-context chords. A component that needs a bare key which a keymap binds
to a *global* command sets the `editora.claimsKeys` property (`KeyDispatcher.CLAIMED_KEYS`) to the
`Set` of chord tokens it handles itself: the Project tree claims `f2` and `delete` (rename / delete
the selected file — `f2` is `lsp.rename` in three keymaps), the Bookmarks and Notes trees claim
`delete`. Put it on the node that should have the key (the tree, not its panel), and keep it small.
The Project Map surface claims its own chords the same way (history, fit, sibling moves, row keys),
and only while it is the focus owner. A claim also lets an *unbound* plain-`Alt` chord through
(`M-left`), which the Windows menu-mode guard otherwise consumes: the claiming component must consume
it, and the dispatcher's scene-level handler (`consumeClaimedAlt`) does so if it comes back unconsumed.

A **text field needs no opt-in**. When the event target is (inside) a `TextInputControl` — or an
editable combo box / spinner — `inTextInput(target)` is true and the dispatcher leaves it the same
editor-context chords: the field's caret is not the document's, so `C-k`, Ctrl+V or Ctrl+Z typed in
the Find bar must edit the field, never the buffer behind it. (The editor is a RichTextFX area, not a
`TextInputControl`, so it never matches.) The one exception is `edit.cancel`, which stays global for
a bare text field so `C-g` still closes the find bar. The decision is the pure
`leftToFocusOwner(commandId, ownsKeys, textInput)`. The dispatcher only steps aside; the field gets
the configured chords by installing `TextInputKeymap.installShared(field)` (the shared keymap is
registered by `WindowManager`'s constructor). A field that does not install it still keeps JavaFX's
built-in editing keys.

### A modal layer (Vim mode)

`setModalKeys(ModalKeys)` installs a layer that is offered every key **before** the keymap, while no prefix or
prefix argument is pending: `pressed(event)` for a press and `typed(event)` for a character. A key it takes is
consumed. A press it takes swallows its paired `KEY_TYPED` (`consumedPress`), and a macro being recorded gets the
key (or, for a character, the text) just as it would from the focused control. It is the one thing asked about a
replayed (`SYNTHETIC`) event, so a macro recorded in Vim's normal mode replays as Vim keys; for those it leaves
`consumedPress` alone. `ui/VimSupport` is the only layer; see [Vim mode](vim.md).

### `setPreDispatch` hook

`setPreDispatch(BiPredicate<String, EventTarget>)` is a first-look hook consulted only when no
prefix is pending: given the chord token + target, returning true means it handled the key (the
event is consumed and dispatch stops). `MainController` uses it so `M-g` closes a focused tool
window:

```java
dispatcher.setPreDispatch((token, target) -> {
    if (!"M-g".equals(token)) return false;
    ToolWindow tw = toolWindows.toolWindowOf(target);
    if (tw == null) return false;
    toolWindows.close(tw);
    // refocus the editor
    return true;
});
```

### Windows/Linux Alt menu-mode fix

On Windows a bare `Alt` — or an *unbound* `Alt+<key>` — is treated by the OS as menu/mnemonic
activation, which puts the native window into "menu mode": that freezes `KEY_TYPED` app-wide and
breaks the many `M-` chords (`M-x`, `M-g`, `M-1`…`M-9`, …) until restart. So on non-macOS,
`handle()` consumes a bare `Alt` press and any unbound key pressed while plain Alt is held, and
`install()` adds a `KEY_RELEASED` filter that consumes the bare `Alt` release.

The plain-vs-AltGr decision is the pure, unit-tested predicate:

```java
static boolean plainAltActive(boolean isMac, boolean altDown, boolean controlDown) {
    return !isMac && altDown && !controlDown;
}
```

AltGr is reported as Ctrl+Alt, so requiring Alt-down **and** Ctrl-up excludes it — international
AltGr typing and explicit Ctrl+Alt chords keep working. macOS is never affected (Option = Meta),
and a *bound* `M-` chord still runs and consumes normally.

### Reaching the menu bar from the keyboard

Because a bare `Alt` is consumed (above), it does not open the menu bar as it does in a stock JavaFX window,
and three keymaps give `F10` to the debugger. So the bar has a command of its own: `view.focusMenuBar`
(`MainMenuBar.openFirstMenu`) opens the first menu with the keyboard on it, and the arrow keys walk the bar
from there. Every keymap binds it: `f10` in Emacs and IntelliJ, where `F10` is free, and `C-S-f10` in CUA,
VS Code and Sublime, where `f10` is Step Over. When there is no bar in the window to open (it is hidden, or
it is the macOS system bar) the command says so in the status bar.

The Help menu's keyboard reference is the keybinding editor: `help.keyboardShortcuts` opens Settings on the
Keymaps page (`SettingsWindow.showKeymaps`). The Help menu's rows follow one order in every Pauta app, which
`MenuBarModelTest.theHelpMenuFollowsTheOrderEveryPautaAppUses` holds: Command Palette, Documentation, Keyboard
Shortcuts, Welcome Page, Check for Updates, Message Log, Debug Log, Report a Problem, Pauta Conformance, About.

### AltGr is typing, not `C-M-`

Because AltGr arrives as Ctrl+Alt, AltGr+E (the euro sign on DE/ES/IT layouts) is indistinguishable
by modifiers from `C-M-e` — the command ran and the character was dropped. The key itself differs,
though: AltGr is reported as `KeyCode.ALT_GRAPH`, Left Alt as `KeyCode.ALT`. The dispatcher tracks
whether the AltGr key is held, and while it is, a Ctrl+Alt press is left alone so its `KEY_TYPED`
delivers the character (`altGrText(isMac, ctrl, alt, altGrHeld)`, pure). Ctrl+**Left**Alt+letter still
dispatches. The flag clears on the AltGr release and on any key pressed without Alt, so a release
lost to another window cannot stick. The character carried by the press is deliberately not
consulted: it is the key's unmodified character on Windows and another script's letter on Cyrillic
or Greek layouts.

## The keybinding editor

Settings → Keymaps lists every command (from `CommandRegistry.all()`) with its current chord and
lets the user rebind, reset, or reset-all. The mutation logic is the pure, toolkit-free
`KeybindingEdits`, operating over the base bindings + the current user-overrides map:

- `rebind(base, overrides, commandId, newSeq)` — drop the command's prior user entries, suppress
  each base default chord that isn't the new one (via the `UNBIND` sentinel), then bind the new
  chord. A blank `newSeq` falls back to `clear`.
- `clear(base, overrides, commandId)` — drop user entries and suppress every base default.
- `reset(base, overrides, commandId)` — drop user entries and remove the command's
  default-suppressors so the base default reappears.

`defaultChords(base, commandId)` lists every base chord bound to a command.

`MainController` wires it through the `SettingsWindow.ShortcutActions`/`Shortcut` interface:

- `shortcutRows()` builds the rows from `registry.all()` + `invertBindings()` (the current
  effective chord per command, already formatted by `KeymapManager.displayChords`).
- `baseBindings()` is a fresh `KeymapManager.loadNamed` of the active keymap with **no** overrides
  — the defaults to rebind/reset against.
- `rebindShortcut`/`resetShortcut`/`resetAllShortcuts` call the `KeybindingEdits` helpers, persist
  the result to `Settings.keybindings`, and call `reloadKeymap()` so the change is live across all
  windows (overrides are shared by every window and belong to the active keymap).

The **recorder** turns a row into a live capture field that calls `KeyDispatcher.chord(e)`
(space-joining a multi-key sequence; Esc cancels) — it runs in the Settings window's own scene, so
there's no global dispatcher to interfere. The **conflict check** lives in
`SettingsKeymapsPage.rebindWithConflictCheck`: before binding, `ShortcutActions.commandUsing(seq)` (→
`KeymapManager.commandFor`) reports whether the chord is already taken, and a confirmation dialog
warns before stealing it. The same path serves the inline Macros keybinding row.

The user's bindings persist in `Settings.keyBindings`, **one set for every operating system**: keymap id →
command id → the chords the user gave it (an empty list: unbound), serialized with the rest of
`settings.json`. [`UserKeyBindings`](../../src/main/java/com/editora/command/UserKeyBindings.java) is the
pure translation between that and what a keymap takes (overrides, chord → id with a blank id meaning UNBIND):

- **Stored by command, not by chord.** A rebind also unbinds the command's default chords, and those are
  `Cmd` chords on macOS and `Ctrl` chords elsewhere; stored as chords, a Mac's unbinds unbound nothing on
  Linux and the command ended up bound twice (#439, which was first fixed by keeping two maps). So only the
  intent is stored, and `UserKeyBindings.derive` works each system's overrides out when the keymap loads,
  against that system's own defaults (the plugins' chords included). An edit is made on the derived overrides
  with `KeybindingEdits` as before, and `UserKeyBindings.edit` writes back only the commands it changed.
- **Chords are stored as Windows and Linux write them.** A keymap with a `.mac.json` variant reads `C-` as
  `Cmd-` on macOS; Emacs, which has none, reads chords as written. A chord recorded on a Mac that the others
  cannot type (the real Control key in a variant keymap, `Cmd` in Emacs) goes in `Settings.keyBindingsMacOnly`
  and is used on macOS alone. A chord macOS takes for itself (`Cmd-Space`) is left out there, and the command
  keeps its default on the Mac.
- **Per keymap**, because the same chord is a different command in another keymap: bindings made in one wait
  there while another is active. `KeymapLayers.switchKeymap` moves only the bindings of commands no bundled
  keymap binds (a macro, an external tool, a run configuration), unless the chord is taken in the new keymap.
- [`UserKeys`](../../src/main/java/com/editora/ui/UserKeys.java) is where this meets `Settings`, the running
  OS and the active keymap: `UserKeys.overrides(settings)` to read, `UserKeys.edit(settings, base, overrides)`
  to write. Nothing else touches the two maps.

## Pickers, input cards and row menus

- **Picker navigation** resolves through the keymap in
  [`ui/PickerKeys`](../../src/main/java/com/editora/ui/PickerKeys.java): the arrows,
  PageUp/PageDown, Ctrl/Cmd+Home/End, Enter and Esc always work, plus whatever the active keymap
  binds to `nav.lineDown`/`lineUp`/`pageDown`/`pageUp`/`docStart`/`docEnd`/`edit.cancel`. A picker
  must not match `Ctrl`+letter itself — in the GUI keymaps those letters are global commands that
  the dispatcher runs first. `PickerKeys.navigate(list, action, selectable)` is the shared cursor
  movement (wrapping Up/Down, clamped paging, header/disabled rows skipped), and
  `PickerKeys.legend(...)` builds the hint line from the live keymap out of the `pickerKeys.*`
  catalog entries, each time the card is shown. A picker-local key (the palette's "docs") is chosen
  with `PickerKeys.freeChord`, so it is one the keymap leaves unbound.
- **One picker for every list choice.** A choice among a list is a
  [`QuickOpen`](../../src/main/java/com/editora/ui/QuickOpen.java), never a `ChoiceDialog`
  (`QuickOpenPlaceholderFxTest` scans for one): the Git reset mode, the mainline parent of a merge to revert
  and the settings backup to restore are pickers like the rest. A window other than the editor's gets an
  `OverlayHost` of its own for it, as Settings and the Project Map have. A choice that has a usual answer
  opens on it (`setCurrentItem`), and a cancel that must be reported uses `setOnCancelled`.
- **A picker is never a blank card.** With nothing to choose from the list says so: the picker's own sentence
  where it sets one (`setPlaceholder`, "No bookmarks in this project") and a general one otherwise; with a
  query that matches nothing it says "No matches". A picker may instead say so in the status bar and not
  open.
- **Find bars other than the editor's.** A console (Output, Run, External Tools, Debug, a test's output) and
  the Application Log each carry a [`ConsoleFindBar`](../../src/main/java/com/editora/ui/ConsoleFindBar.java),
  and each has a command of its own ([`FindBarCommands`](../../src/main/java/com/editora/ui/FindBarCommands.java):
  `buildOutput.find`, `run.findInOutput`, `externalTool.findInOutput`, `debug.findInConsole`,
  `test.findInOutput`, `debugLog.find`) that shows the panel and opens the bar, and steps to the next match
  when the bar is open. The keymap's `find.show` chord pressed in the view reaches the same bar. A console
  paints every match while its bar is open, the active one more strongly: the panel lays
  `ConsoleFindBar.withMarks(area, scroll)` in place of the scroll pane (or adds `ConsoleFindBar.marks(area)` to
  a stack it already has), which is the editor's `SearchHighlightOverlay` over that console. Output that
  arrives under an open bar is searched and painted too. A Project Map card does the same for its own find.
  A plain `TextArea` (the Application Log) draws one selection and nothing else, so its bar shows the active
  match alone.
- **Console filters.** The Run console and each Output tab also carry a
  [`ConsoleFilter`](../../src/main/java/com/editora/ui/ConsoleFilter.java): the log viewer's `LogControlBar` (without
  Follow) over a second read-only area holding the lines that pass, which the panel shows in the console's place while
  a filter is set. `run.filterOutput` and `buildOutput.filter` (also in `FindBarCommands`) toggle it. The find bar
  searches whichever area is shown. Nothing listens to the console while no filter is set.
- **`OverlayHost`** dismisses on Esc or the keymap's cancel chord and keeps keyboard focus inside the
  card while it is up (a focus listener, so cards that use Tab themselves are unaffected).
  **`OverlayInput`** runs the primary action on Enter unless a button has the focus, in which case
  Enter activates that button (`onEnter`, pure).
- **Row context menus**: a keyboard menu request (Menu key / Shift+F10, the same chord on macOS) targets
  the focused `TreeView`/`ListView`/`TableView`, never a cell. A tree, list or table whose menus live on
  its cells (a table's on its rows) calls
  [`RowContextMenu.install(control)`](../../src/main/java/com/editora/ui/RowContextMenu.java), which
  re-fires the request at the selected row's cell with coordinates on that row. A control with one menu of
  its own (`control.setContextMenu(menu)`, items acting on the selected row) calls
  `RowContextMenu.anchor(control, menu)`: JavaFX would open it in the middle of the control. A handler that
  builds its menu per request shows it at `RowContextMenu.menuPoint(control, event)`. In each case the
  selected row is scrolled into view first and the menu opens under it.
- **Destructive menu rows** (delete, discard, revert, reset) carry the `danger` style class, which draws
  their text in `-color-danger-fg` (`app.css`). A right-click menu adds it to the item; the menu bar's
  destructive commands are the set in `MenuBarModel`, applied where `MainMenuBar` builds a row. Rows that
  close, hide or stop something, clear output or edit text are not marked.
- **A row menu for a list or tree** is built with
  [`RowMenus`](../../src/main/java/com/editora/ui/RowMenus.java): `RowMenus.row("panel.verbSelected", icon,
  this::verbSelected)` makes a row titled as the command is (without its category), showing the command's
  chord, and `RowMenus.install(control, hasRow, rows…)` gives the control that one menu, opened at the
  selected row by the keyboard and disabled while nothing is selected. Every row is a command's: register
  the command (`registerRowCommands` in `WindowCommandRegistrar`) on the same panel method the row calls,
  which answers false when no row is selected so the command can say so. A Copy row whose control answers
  the keymap's Copy chord (`RowMenus.onCopyKey`) shows that chord.
- **The lists' shared row commands.** Lists whose rows had no menu (the Settings pages', the Project Map's cards
  and columns, the debugger's views and windows, Backlinks, a build tool's task tree) do a handful of things to a
  row, each the same everywhere, so they share seven commands rather than one each:
  [`ListRowCommands`](../../src/main/java/com/editora/ui/ListRowCommands.java) registers `list.open` (what Enter, a
  double-click or the page's button for the row does), `list.copy`, `list.rename`, `list.toggle` (a tick),
  `list.remove`, `list.moveUp` and `list.moveDown`. A list binds what each does to it (`ListRowCommands.row`, kept
  in the control's own properties, never in a static map); the command looks for that binding from the focus owner
  of the focused window up, then in every other window's focus owner, so the palette reaches a Settings or Map list
  too (that window is brought forward first, so a row is never removed in a window the user is not looking at),
  and says so on the status line when there is no such list (`status.list.noTarget`) or no row is selected
  (`status.list.selectRow`). `buttonRow` makes a row out of a page's button: the row keeps the button's own words
  (it follows them: Disable becomes Enable), is disabled while the button is (`enabledWhen`, which
  `RowMenus.install` honours), and fires it, so the button's own handler, confirmation included, is what runs.
  `copyRow` is the Copy row and the Copy key together. A Project Map card's button that is not one of these verbs
  gets a card command of its own (`MapButtonCommands`, `ListRowCommands.mapButtonRow`): Open Changed File in
  Editor, Compare Changed File, Edit Trail Stop Note…. `RowMenuCoverageTest` (guard) reads every `ListView`,
  `TreeView` and `TableView` in the source and fails on one with no menu that is not left out with a reason
  (pickers, lists that only navigate).
- **A panel's right-click rows are its family's commands.** A row whose action no command ran gets a command in
  its panel's family, acting on the selected row (a right-click selects the row first), and the row is tagged with
  it (`MenuChords.tag`) so it shows the chord. The row and the command call one method; the command answers with a
  status line when there is no row, or the row's menu would not offer it there. They live in small classes beside
  the button ones, each a `static void register(MainController)`:
  [`ProjectRowCommands`](../../src/main/java/com/editora/ui/ProjectRowCommands.java) (the Project tree's file menu,
  `project.renameSelected`, `project.stageSelected`…: `ProjectPanel.runRowCommand` runs a `Row` on the tree's
  selection, or on the Map's selected row while the Map's rows have the keyboard, with the menu's own rules in
  `refusal`), [`GitRowCommands`](../../src/main/java/com/editora/ui/GitRowCommands.java) (the Commit window's
  `git.openSelected`…, the Git Log's changed files `git.log.showFileDiff`…, and the Stash list's rows, reached by a
  picker of the stashes as `git.unstash` reaches Apply), [`PanelRowCommands`](../../src/main/java/com/editora/ui/PanelRowCommands.java)
  (Local History, Bookmarks, Personal Notes, Test Results) and
  [`DebugRowCommands`](../../src/main/java/com/editora/ui/DebugRowCommands.java). A menu built for its selection
  under rules of its own (the Debug window's Variables view, a Bookmarks row) gives its commands the menu itself: the
  panel's `runMenuRow` builds the menu as a right-click would and fires the row tagged with the command
  ([`MenuRows.fire`](../../src/main/java/com/editora/ui/MenuRows.java)), so the command runs exactly the row, and only
  where it is offered. A command acts on a window that is open: never on a selection nobody can see.
- **The Project Map's rows and buttons** are the `projectMap.*` commands of
  [`MapMenuCommands`](../../src/main/java/com/editora/ui/MapMenuCommands.java) (the options menu, the filters, the
  zoom bar, the results strip, a column's header, the map's and a declaration's row menu, a card's menu and buttons,
  the other cards' bars and menus). One mechanism serves them all: walking up from the Map scene's focus owner,
  `MapButtonCommands.find` takes the first action bound to the command or the first menu (`MapButtonCommands.menu`,
  built for the selection or the caret as a right-click builds it) with a row marked with it
  (`MapButtonCommands.row`, which keeps a chord the row already shows), and chooses that row as a click does. A row
  the menu shows disabled, or a bound action that answers false, is refused with `status.projectMap.rowUnavailable`;
  nothing that offers it, with `status.projectMap.notOffered`. Lists of named things (working sets, trails, the
  breadcrumb) are picked from a `QuickOpen` over the Map window. See
  [the Project Map's guide](project-map.md#every-row-and-button-is-a-command-kbd-01-menu-05).
- **The other panels' rows and buttons: one walk from the keyboard.** The rows and buttons of the smaller panels, the
  debugger's popups and secondary windows, the diff and merge views, the find bars, the banners and the Welcome page
  are the commands of [`PanelCommands`](../../src/main/java/com/editora/ui/PanelCommands.java) (`terminal.copy`,
  `preview.copyAll`, `http.saveResponse`, `diff.toggleWrapLines`, `find.toggleCase`, `edit.clearSearchField`,
  `crypto.decryptLocked`, `print.nextPage`…). They are found the way the Map's are: the mechanism moved from
  `MapButtonCommands` into [`FocusCommands`](../../src/main/java/com/editora/ui/FocusCommands.java), which
  `MapButtonCommands` extends so the Map's call sites read as before. A control `bind`s a command or `press`es its
  button (kept in the node's properties), and a node offers the rows of the menu a right-click would open there for its
  selection (`menu`, `shownMenu` for a context menu set up by its showing handler); each row is tagged with its command
  (`row`, or `also` without showing its chord). `FocusCommands.run` looks from the focus owner of the focused window up,
  then of each other window (a popup that takes no focus, the value popup, is looked in below its root), then below what
  the main window shows (`PanelCommands.showing`: the active tab and each open tool window), and last below each
  window's root (the Settings page that is open), so the palette reaches a terminal, a diff or a Settings button while
  the keyboard is in the editor. A node that is one row of many (a Doctor check, a Welcome
  entry, a search field, a merge conflict) is `focusOnly`: it answers only with the keyboard in it. A disabled or hidden
  row or button is refused with `status.rows.notOffered`, as is a command nothing offers; a command marked on several
  rows (a TODO's priorities and keywords, the debug session strip) asks which in a `QuickOpen`. Classes outside `ui`
  (the terminal's view, the Markdown preview, the notice bar) offer rows and buttons through `MenuChords.offerRows` and
  `MenuChords.offerButton`, the same properties. An existing command that a row in another place stands for first runs
  that row where the keyboard is (`FocusCommands.runWhereFocused`): the Variables view's Copy Value and Add to Watches
  in the Evaluate window and the value popup, `debug.watchEvaluated` in the Evaluate window, `find.next` / `find.previous`
  in a console's find bar, and `maven.updateVersions`, `maven.showActions` and `maven.runCustom` on a pom's row of the
  Project tree or the Map. `MenuRowCommandCoverageTest` (guard) counts, per file, the menu rows the source builds that
  are tagged with no command, and fails on one more than the reasons it lists (a row that names a thing reached by a
  picker command, a placeholder, a value in a dialog); it cannot follow a row-building helper to its callers.
- **The Git managers' buttons.** A [`GitManagerOverlay.Action`](../../src/main/java/com/editora/ui/GitManagerOverlay.java)
  names its command (`git.addRemote`, `git.removeWorktree`…); the card's list has a right-click menu of the same
  actions, tagged with those commands. A command acts on the row selected in the card while it is up (and shows the
  card again after, as the button does), and on one picked from the repository's otherwise.
- **Read-only text views: Copy and Select All.** A console, a diff's sides and its unified view, the hex viewer and the
  HTTP response are marked with their own Copy and Select All (`ConsoleContextMenu.mark`); `edit.copy` and
  `edit.selectAll` run those while the focused window's keyboard is in such a view (`ConsoleContextMenu.runInFocusedView`)
  and act on the editor otherwise, so a view's Copy row, tagged `edit.copy`, does what the command does there. A
  console's keys go through `ConsoleNav` as before, whose Copy copies the selection only.
- **Every menu row has the menu bar's layout** (MENU-18). A right-click or drop-down row is a stock `MenuItem`;
  `app.css` (`.context-menu .menu-item > .graphic-container`, `> .left-container`, `> .label`) gives it a 22 px icon
  column with 8 px to the title, a check or radio row's tick in the same column, and 18 px before the chord, as
  `MainMenuBar.rowContent` lays out a menu bar row. JavaFX gives a menu's graphics one column as wide as the widest,
  so a row without a glyph keeps it; a menu where no row has a glyph or a tick is marked `menu-blank-column` as it
  shows ([`MenuRowLayout`](../../src/main/java/com/editora/ui/MenuRowLayout.java), installed in `App` with
  `ContextMenuDismissal`), and its titles get the column as padding. The skin lays ticks and glyphs out in two
  columns, one after the other; a menu with both kinds of row is marked `menu-shared-column`, and the stylesheet
  gives the ticks' column no width and moves the tick to the middle of the glyphs' column. (A tick row with a glyph
  of its own needs both columns, so such a menu keeps them.) `MenuRowLayoutFxTest` measures the rows.
- **Naming a button**: an icon-only button gets its tooltip and its accessible text in one call, from one
  string: `Icons.button` / `Icons.toolbarButton` when it is built, `Icons.name(control, name)` afterwards and
  again whenever the name changes (`com.editora.editor.ControlNames.name` is the same call for the editor
  package). A `setTooltip` beside a separate `setAccessibleText` is the thing to avoid: the two drift.
  A button that runs a command is named with
  [`CommandTips.name(control, "command.id")`](../../src/main/java/com/editora/ui/CommandTips.java): the
  command's title without its category and the keymap's chord, "Save (C-x C-s)", named again on a keymap
  switch (`CommandTips.refresh()`, from `SettingsReapply`). A third argument supplies the title where the
  command's would mislead (a toggle that reads Maximize or Restore) or says less than the button does where
  it stands ("Hide this preview's Structure" on a Map column). Those buttons keep their words on purpose:
  the state or the place is what a sighted user and a screen reader both need from the name, and the chord
  shown is still the command's. A fourth argument adds a line under the name
  (what the diff bar's Swap does). A supplier must not capture the view the button sits in more than it
  needs to: the tip lives in the control's own properties so that it cannot pin a closed window.
- **Toolbar buttons stay out of the Tab order** (`setFocusTraversable(false)`, which `Icons.toolbarButton`
  does) when a command also runs what they do. A toolbar button with no command behind it stays a Tab stop
  until it has one: taking it out would leave it to the mouse alone.
- **A button gets its command in its area's `…ButtonCommands` class**
  ([`MapButtonCommands`](../../src/main/java/com/editora/ui/MapButtonCommands.java),
  [`DiffGitButtonCommands`](../../src/main/java/com/editora/ui/DiffGitButtonCommands.java),
  [`DebugBuildTestButtonCommands`](../../src/main/java/com/editora/ui/DebugBuildTestButtonCommands.java),
  [`PanelViewerButtonCommands`](../../src/main/java/com/editora/ui/PanelViewerButtonCommands.java)), each a
  `static void register(MainController)` that `MainController` calls after the window's other commands. The
  button and the command call one package-private method on the panel, and the button is named after the
  command. Where there are several targets the command acts on the one in use: the active tab's viewer, the
  session the Debug window shows, and on the Project Map the card the keyboard is in
  (`MapButtonCommands.actionAt` walks up from the Map scene's focus owner to the first node that took the
  command with `bind`; a column or a note stuck on a card passes what it did not take to its card with
  `stuckOn`). A command with nothing to act on sets a status line that says why and does nothing else: it
  never opens the window it would act on. A control inside the content (a card's title-bar buttons, a
  viewer's bar) keeps its Tab stop; only a button of a toolbar leaves the Tab order.
- **Tooltip delay**: every tooltip is made by `ControlNames.tooltip(text)` (or `ControlNames.tooltip()` for
  one whose text is set later), which gives it `ControlNames.TOOLTIP_DELAY` (400 ms); `ControlNames.name`,
  `Icons.name`, `CommandTips` and `LazyTooltip` go through it. Never `new Tooltip(…)` and never
  `setShowDelay`: `TooltipDelayTest` fails on either outside `ControlNames`, and on a tooltip declared in
  FXML. The delay cannot live in the stylesheet: `-fx-show-delay` does not survive the precompiled `.bss`
  form (`StylesheetBinaryTest`).
- **Tooltips are built on first hover**: a `Tooltip` is a popup window with a scene of its own, and a window
  used to build a few hundred before its first paint. A control gets its tooltip text with
  `ControlNames.tip(control, text)` (`name`, `Icons.name` and `CommandTips` use it), which keeps the text and
  builds the tooltip on the control's first `MOUSE_ENTERED` (the tooltip's timer starts on the moves that
  follow); call it again to change the text, with `null` to remove it. Until then the text is the control's
  accessible help, unless it has help of its own, so a screen reader hears what it would read from the
  tooltip. Read the text with `ControlNames.tipText`, not `getTooltip()` (null until the hover); a test that
  needs the `Tooltip` itself calls `ControlNames.builtTooltip`. A tab's tooltip works the same way
  (`ControlNames.tip(Tab, text)`, one handler per tab pane), and a non-control node uses `LazyTooltip.install`.
  `LazyTooltipsFxTest` fails when a new window builds any tooltip before a hover, and names where.
- **Context menus are built when first asked for**: a `ContextMenu` is a popup window too, and a window used to
  build about forty before its first paint (one per tool-window stripe button, two per tab). Give a control its
  menu with `LazyContextMenu.install(control, supplier)` and a tab with `LazyContextMenu.install(tab, build)`:
  a `CONTEXT_MENU_REQUESTED` filter (on the control, or one per tab pane) builds and sets the menu, so the
  control's or the header's own handler shows it as before, for a right-click, the Menu key and Shift+F10 alike.
  Code that reads the menu back calls `LazyContextMenu.menuOf` (`FocusCommands.ownMenu` does), not
  `getContextMenu()` (null until then). `LazyContextMenuFxTest` fails when a new window has any control or tab
  with a menu before a right-click, and names it.
- **A menu bar row whose command cannot run stays, grayed, and says why** (KBD-04 in Pauta 6.2.0).
  `MainMenuBar.refreshEnablement` asks `Chrome.disabledReason` for every row and `MainMenuBar.showAvailability`
  shows the answer: the row keeps working as a row (a disabled node gets no mouse events, so no tooltip, and
  the keyboard skips it), carries the `unavailable` style class (dimmed in `app.css`), a tooltip with the
  sentence the Command Palette shows for the same command (`MainMenuBar.reasonSentence`, which
  `MainController.disabledCommandReason` also uses), and that sentence in its accessible text. Choosing it says
  the reason in the status bar (`status.commandUnavailable`) instead of running. On the macOS system menu bar
  a row is a plain item AppKit draws, so there it is only disabled. Tests ask `MainMenuBar.showsUnavailable`,
  which holds for either drawing.
- **A right-click or drop-down row that cannot run says why too** (KBD-04), with
  [`editor/RowReasons`](../../src/main/java/com/editora/editor/RowReasons.java). A row is grayed by its own code
  for a reason of its own (no selection, nothing to undo, the first tab), so its code names the reason: where it
  said `item.setDisable(cond)` it says `RowReasons.when(item, ok, "row.unavailable.…")`, `because(item, key)` (a key
  or null), `featureOn(item, on, toggleId)` (the palette's "turned off" sentence) or `bind(item, value, key)`. The
  sentence is one sentence ending in a period, from the `row.unavailable.*` keys or an existing
  `palette.disabled.*` one. A row that is a label rather than a command ("No recent files", "(none)") is a
  `RowReasons.placeholder`: disabled with no reason, as it always was. Helpers carry it: `RowMenus.install` says
  `row.unavailable.noSelection` (or the key it is given), `ListRowCommands.enabledWhen` takes the row's key, and a
  row that fires a page's button says what `ListRowCommands.because(button, …)` gives, else the end of the list for
  Move Up / Down, else that nothing is selected.
  - **The row stays disabled.** Unlike the menu bar's `CustomMenuItem`s, a context menu draws a plain row with a node
    of its own (`ContextMenuContent.MenuItemContainer`) that is never itself disabled, only marked `:disabled` for the
    stylesheet: it still gets the pointer, the keyboard's focus and the arrow keys (verified on JavaFX 27). So the
    row keeps `setDisable(true)`, and JavaFX refuses it on every path it owns: a click, Enter and Space
    (`doSelect`, which also flips a check or radio row only when enabled), an accelerator, a screen reader's press, a
    submenu's opening. The one path JavaFX leaves open, `MenuItem.fire()`, is closed by an `ActionEvent` filter
    `RowReasons` puts on the row: it consumes a disabled row's action before any handler runs, and a disabled
    submenu's filter refuses its rows' actions too. A grayed row looks as it always did.
  - **As the menu shows** (`RowReasons.install`, from `MenuRowLayout.install`), each row with a reason gets on its
    node a tooltip (as the palette's), the reason as the node's accessible help and in its title's spoken text, and
    a click / Enter / Space filter that says `status.commandUnavailable` in the status line of the window the menu
    belongs to (each editor window puts its status line on its stage, `RowReasons.sayIn`; a secondary window's goes
    to the editor window that owns it) and closes the menu, as a menu bar row does. A submenu's rows are drawn in a
    popup of their own, where `MenuItem.getStyleableNode()` does not look: `RowReasons.rowNode` finds them among the
    showing menus' row nodes, which the skin marks with their item (the `MenuItem.class` property). JavaFX's own
    menu of a text field or text area is explained the same way as it shows (`explainTextInputMenu`): Undo, Redo,
    Cut, Copy, Paste and Delete get the reason JavaFX grayed them for; none is made available.
  - **The commands say the same.** `FocusCommands` (and so the Map's commands, `PanelRowCommands`, `ProjectRowCommands`)
    finds a grayed row's reason with the row (`Found.reason`, a disabled submenu's for the rows under it) and says
    `status.commandUnavailable` with it; `status.rows.notOffered` stays for "nothing here offers it". `FocusCommands.choose`
    refuses a disabled row. Tests ask `RowReasons.showsUnavailable` / `reasonOf`; `MenuRowReasonCoverageTest` (guard)
    fails on a menu row grayed with `setDisable` or `disableProperty` outside `RowReasons`.
- **A main toolbar button is disabled while its command cannot act.** `WindowToolbar.refreshCommandState`
  gives every toolbar button, one added from the catalog included (`track`), the answer the menus and the
  palette give for its command (`Chrome.paletteEnabled`); `MainController.refreshMenuEnablement` pushes both
  from a tab switch, Git finding a repository and a debug session changing state. A command that needs
  something to act on says so in `Chrome.contextReason`, once, for all three. The buttons with a finer state
  (Save, Undo, Redo, Cut, Copy, Paste, the splits, the run buttons) keep the events that set it.
- **A toolbar that builds names of a form of its own** (the debugger's, which adds the panel's letter to the
  chord) calls `CommandTips.follow(anchor, refresh)` so that a keymap switch names it again with the rest.
- **Chords on menu rows**: a right-click or drop-down row that does what a command does is tagged with that
  command's id, [`MenuChords.tag(item, "command.id")`](../../src/main/java/com/editora/editor/MenuChords.java),
  and then shows the command's chord in the menu's right-hand column. The chord is read from the live
  keymap each time a menu opens, never typed into a string, and an unbound command leaves the cell empty.
  Tag a row only when pressing the chord does the same thing to the same target:
  - a row for the selected row of a panel, tagged with the command that acts on that panel's selection;
  - a row in the menu of a text view, tagged with the command that view answers when it has the keyboard;
  - a tab's row, tagged with the command that does the same to the active tab (and likewise a tool
    window's header row and the focused tool window).

  A row that acts on a file in a tree while the command acts on the active editor's file is not tagged,
  and neither is a row that passes an argument the command would ask for. Where the same builder serves
  two places and only one is the command's, tag conditionally (the Commit window's Stage row, a Project
  Map card's Copy). A key a control handles itself with no command behind it (the terminal's copy and
  paste keys) is a fixed key, set as a plain accelerator. `MenuChordTagsSourceTest` fails on a tag whose
  literal id is no command.

## Undo Last Removal

`edit.undoRemoval` (Edit menu, no default key in any keymap) takes back the newest small removal of its window: the
removals that ask nothing because they are frequent (a watch, a breakpoint with a condition, a key binding, a
dictionary word, a setting reset to its default). Each window's `MainController` holds one
[`RemovalUndo`](../../src/main/java/com/editora/ui/RemovalUndo.java), twenty entries, emptied when the window
closes; a coordinator reaches it as `host.removalUndo()`, and the window's Settings records on the same one, so a
removal made in Settings is said in the editor window's status bar and undone from the editor window (the Settings
window has no key dispatcher and no palette of its own). The contract of a recorded restore is in
[conventions](../conventions.md) beside the rule for a question before something is lost.

## Adding a command

See [extending.md → Add a command](../extending.md#add-a-command). In short: register in
`MainController.registerCommands()`, add `command.<id>` + `command.<id>.desc` to all six i18n
catalogs, and (optionally) add a chord → id mapping in the bundled keymap JSON (and the `.mac`
variant for GUI keymaps). The palette and keybinding editor populate from the registry, so a
properly registered command appears automatically — never wire a user-facing action that bypasses
the registry.

## What `KeymapsTest` guarantees

[`KeymapsTest`](../../src/test/java/com/editora/command/KeymapsTest.java) guards every bundled
keymap without a GUI:

- **Parse + valid ids** — each keymap (including `.mac` variants) parses, and every value is a real
  `command.*` i18n key (the registry-independent source of truth).
- **Canonical token order** — every chord token uses modifiers in the exact `C- M- Cmd- S-` order
  `KeyDispatcher.chord()` emits.
- **Base ↔ `.mac` parity** — for each GUI keymap, the base and `.mac` files bind the **same set of
  command ids** (only the accelerators differ).
- **UNBIND behavior** — a blank override value removes a base chord (`applyOverrides`).
- **Registry resolves** — every `AVAILABLE` id loads non-empty on both the base and `.mac` paths.
