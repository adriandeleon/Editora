# Conventions

The rules a change must follow to be mergeable. Most PR review comments come back to one of
these. (See also [performance.md](performance.md), which is a convention important enough to
get its own page.)

## Every feature is a Command

Editora is command-driven. Every user-facing action is a registered
`command/Command` (id + title + runnable) through `WindowCommandRegistrar.registerCommands()`. The command
palette, the keybinding editor, and toolbar buttons all dispatch through the registry, so a
properly registered command is discoverable for free.

- **Never wire a UI handler straight to logic** when a command fits — register the command and
  have the button/menu run it by id.
- If it needs a key, add a binding to the bundled keymap(s) (see
  [extending.md](extending.md#add-a-command)). A keymap only changes accelerators; a command
  must work from the palette without one.

## Every setting also needs a palette command

A Settings-window control is not enough on its own. Add a command that flips/prompts the
**same** `Settings` field, persists (`requestSave()`), re-applies the feature (e.g.
`applyMarkdownLint()`), and keeps an open Settings window in step (`SettingsWindow.syncAll()`).

- Toggles → `view.toggle*` (or `appearance.`/`debug.` prefixes so the palette's feature-gating
  filter never hides the master toggle).
- Values → a `promptText` prompt or a `QuickOpen` picker; group many per-item settings under
  one picker command.
- Reuse the generic helpers: `toggleSetting` / `promptStringSetting` / `promptIntSetting` /
  `chooseSetting`.
- The command applies the change in its own window only. The other windows follow on their own:
  the shared save notices that preferences changed and re-applies them there (see
  [config-and-migrations](subsystems/config-and-migrations.md#changes-reach-every-window)).

## Adding a setting to the Settings window

A preference touches five places; miss one and it is applied but never saved, or saved but never shown.

1. **Model**: the field, default and getter/setter in `Settings` (with a schema bump and migration, see
   [Config and schema](#config-and-schema)).
2. **Control**: built once in `SettingsWindow` or in the page's own class (`SettingsLspPage`, `SettingsAiPages`,
   `SettingsSyncPage` and the other `Settings*Page`/`Settings*Pages` classes, each holding one area's controls,
   layout and load), its listener writing the field and calling `apply()` — unless `loading` is set. Text fields
   commit on Enter or focus loss (`commitOnEnterOrBlur`), numbers use `IntSpinners.editable` (invalid text is
   marked, never committed). A control's field name is its row in `settings-controls.properties`; a new page
   class goes into `SettingsWindow.controlOwners()`, where the modified marks and the settings tests find it.
3. **Row**: placed on its page with `checkRow` / `controlRow` / `cardRow` and English search keywords. The
   search also reads the row's title, description, prompts and a combo's choices; a list inside a row is not
   searched (see `SettingsSearch`).
4. **Load**: one line in `load()` (or the page's own load) setting the control from `Settings`. Another
   window's change re-runs it, so it must be safe to run at any time.
5. **Palette command and strings**: see the next sections.

`SettingsRoundTripFxTest` changes every switch, number and choice field, restarts on the same config folder
and checks each one reads back — a new control is covered the day it is added; list it there only when it
cannot round-trip (it asks first, or is not a preference). Changes apply as they are made: there is no Save
button on a page (Macros' Save/Revert is the one exception).

## Localize every user-facing string

Never hand a raw English literal to a JavaFX control. Use
`import static com.editora.i18n.Messages.tr;` then `tr("some.key")` (or `tr("key", args…)` for
`MessageFormat` parameters like `Saved {0}`). `NoLiteralUiTextTest` scans the sources for a literal in a
control's constructor, a text setter or a tooltip, and fails on one with two letters side by side. A literal
that is not a word of a language (a program's name as a prompt, the `Aa` glyph, a sample URL) goes in that
test's `NOT_LANGUAGE` list with its reason.

- **Add the key to every** `resources/com/editora/i18n/messages[_<lang>].properties` file
  (English base + `it/es/fr/pt/de/nl/pl/ru/zh/hi`) with a real translation in each. `MessagesTest`'s
  key-parity check fails the build if any locale is missing a key.
- A new `Command` gets its title for free from `command.<id>`, and its palette description from
  `command.<id>.desc` — **every** `command.<id>` must have a matching `.desc` (enforced by
  `MessagesTest`).
- The only deliberately-untranslated tokens are technical identifiers (`UTF-8`, `LF`/`CRLF`,
  `Ln`/`Col`, git verbs, language names, example URLs) and the pre-GUI `--help`/`--version`
  text.
- **Apostrophes follow the value.** A value with a placeholder (`{0}`) is a `MessageFormat`
  pattern: double every literal apostrophe (`l''onglet {0}`). A value without one is shown as
  written: a single apostrophe. `MessagesTest` enforces both in every catalog.
- **Identifiers are not quantities.** A plain `{0}` groups an integer's digits by locale
  ("Line 12,345"). For a line or column, a port, a pull-request number or an exit code write
  `{0,number,#}` and add the key to `MessagesTest.IDENTIFIER_ARGUMENTS`.
- **A count picks its words.** Write a message with a count as a `{0,choice,…}` pattern with a limb for
  each form the language needs, never "file(s)", "Datei(en)" or "immagine/i":
  `{0,choice,0#{0} files|1#{0} file|1<{0} files}`. French says "0 fichier", so its limbs are
  `0#{0} fichier|2#{0} fichiers`. The caller passes the count as a number, not as text: a `choice` cannot
  read a string. A word that does not change (`{0} Vorkommen`, `{1} file` in Italian) needs no limbs.
  `MessagesTest` fails a value with a placeholder and a bracketed ending in any catalog.
- **Polish and Russian counts have four limbs.** Both pick a count's form by its last digits ("2 pliki",
  "5 plików", "12 plików", "22 pliki"; "21 файл", "11 файлов"), which no range can say. Their catalogs write
  every count as `{0,choice,0#{0} plików|1#1 plik|2#{0} pliki|5#{0} plików}`, and `Messages.format` maps the
  count to 0, 1, 2 (ends in 2–4, not 12–14) or 5 before the choice reads it. Only a choice with exactly those
  limits is mapped. Polish takes the `1#` limb for 1 alone; Russian for every count ending in 1 but not 11, so a
  Russian `1#` limb shows the number (`1#{0} файл`), never a literal 1. `MessagesTest` checks both catalogs.
- **Chinese has no plural forms.** A Chinese count is a plain `{0}` or a choice whose limbs differ only for none
  ("没有文件"). Hindi follows English: singular for one, plural for none and more.
- **Command titles keep an ASCII ": " after the family prefix in every language** ("文件: 打开…", not
  "文件：打开…"): the palette, the menus and the Mac app menu split titles there.
- **Modifier keys keep their names.** `Ctrl`, `Alt`, `Shift`, and on a Mac `Control`, `Option` and the
  glyphs, read the same in every language: "Shift+Entrée", never "Maj+Entrée" or "Strg+D". The key caps, the
  keymaps and the docs use one spelling. Other keys (Enter, Esc, Home) may be translated. `MessagesTest`
  looks for the translated names.
- **Dates and numbers follow the system's region, not the bare language.** `Messages.locale` decides the
  locale that formats them, and `App.start` makes it the JVM's default: the system's locale whole when no
  language is chosen or the chosen one is the system's own (an Austrian keeps `de-AT`, and an English
  interface on a French system keeps French dates), and the bare language only when another language is
  chosen. Format with `Locale.getDefault(Locale.Category.FORMAT)` or a formatter that uses it by default
  (`MessageFormat.format`, `DateTimeFormatter.ofLocalizedDate`); never build a locale from
  `Messages.current()`. Since the default can now be any locale, text a program reads (an id, a number in
  a file) is made with `Locale.ROOT`.
- A key used by literal (`tr("some.key")`) must exist: `tr` falls back to the key itself, so a
  missing one ships as visible gibberish. `MessagesTest` scans `src/main/java` for them.

## Keyboard, contrast and assistive technology

A control that works with the mouse but cannot be reached, seen or named from the keyboard is a defect.

- **Icon-only buttons** are built with `Icons.button` / `Icons.toolbarButton` (or re-named with
  `Icons.name`), which set the tooltip **and** the accessible text. Never hand-roll `new Button()` +
  `setTooltip`.
- **On/off settings rows** use `checkRow` / `switchFor`, which yield a `SettingSwitch` (Space/Enter,
  `TOGGLE_BUTTON` role, named by the row title). A bare AtlantaFX `ToggleSwitch` is mouse-only.
- **Keyboard focus** is drawn by the one `:focus-visible` block at the end of `app.css`. `app.css` is an
  author sheet: a base-state `-fx-background-color` there erases the theme's `:focused` variant of the same
  control, so restate the states you override and keep that block last.
- **Motion follows the system.** An animation that moves, fades or flashes part of the window starts
  through `Motion.start(timer, atEnd)`: with the system's reduced-motion setting on it does not run and
  `atEnd` shows its end state at once, and turning the setting on stops what is running the same way. A
  timer that only measures time or coalesces repaints moves nothing and does not go through it.
  `MotionFxTest` lists every `AnimationTimer` and fails on a transition built anywhere else.
- **A picker announces the row it is on.** A picker keeps the keyboard in its text field and moves a
  highlight, so `PickerKeys.navigate` (and a filter that changes the row in front) calls
  `PickerKeys.announce(list)`, which tells a screen reader the list's item changed. A row drawn from nodes
  sets its accessible text, and a row that cannot run says so there with the reason.
- **Every control has a name.** A field, list, tree or box with no text of its own gets one: a `Label` whose
  `labelFor` is the control (`ControlNames.label(text, control)`; a Settings row title and an `OverlayInput`
  form's captions, through `FormLabels.link`, do it themselves), or `setAccessibleText` with the string the UI
  already shows (a filter's prompt, the tool window's title). A list or tree row drawn from nodes is set with
  `setGraphic(CellNames.read(row))`, so it reads as the words it shows. `NamedControlsSweepFxTest` runs every
  command (as `CommandSweepFxTest` does), opens every tool window and Settings page and reads the menu bar,
  and fails on a control, a filled row or a menu row with no name (ACC-01, Pauta 6.2.0).
- **A label or pane that acts as a button is a `PressableLabel`, `PressableBox` or `PressablePane`**
  (`editor/Pressable`): the `BUTTON` role, a screen reader's `FIRE`, Enter or Space, and a primary click all run
  its action; pass `tabStop` false for a gutter mark a command reaches from the keyboard. A status-bar segment
  is a `StatusSegment` (one of these); the echo line is one too, and a new message is announced to the screen
  reader (`StatusSegment.announce`). `ClickHandlersGuardTest` lists every other click handler in the source in
  `click-handlers.tsv` with why it needs no path of its own (a `Control`, the command that does the same, or no
  action at all): a new one fails until it is a pressable or has its line (ACC-02).
- **Two commands move between the regions of the window**, `window.other` and `window.otherReverse` (the
  editor, then each open tool window), and every keymap binds both (`KeymapsTest`).
- **Colour**: text people must read uses `-color-fg-muted` or stronger (`-color-fg-subtle` is ~3:1 —
  disabled/decorative only, and `StyleContrastTest` walks every rule for it); ink on an `-emphasis` fill is
  `-color-fg-emphasis`, never `white`. A warning, an error or a success is painted with its token on
  `app.css`'s `.root` — `-state-amber`, `-state-red`, `-state-green`, each with `-bg` (the role's subtle tint),
  `-hover` (its muted tint) and `-emphasis` (its solid fill) — never with the role behind it
  (`-color-danger-fg`) and never a hex (ICON-07, Pauta 6.2.0). Those three colours mean only "not durable yet" or
  a warning, broken (with breakpoints, a recording and a destructive menu row), and verified (found, added,
  passing, running) (ICON-18): a bookmark, a note, Stop, a deleted line and the Map's heat take the accent or
  the ink. No component rule holds a fixed colour (ICON-08): a colour with no role (a scrim, a shadow, the printed
  paper, the default editor theme's Primer palette, the rainbow hues) is a token on a `.root` block, and a rule
  names it. Content colours that are not states have tokens of their own on the roles: `-ansi-*` for a program's
  ANSI colours, `-data-string` and `-data-literal` for the data previews' highlighting. `StyleColourGuardTest`
  (a guard) holds all three, and fails a colour literal in main code: a canvas painter reads the theme through
  `editor/ThemeProbes` (zero-sized probes styled by an `.ink-probe-*` rule in `app.css`, re-read on a theme change;
  `OverlayPalette.track` for the editor overlays) and falls back to `Color.gray(…)`, never a hue. Categorical hues (the
  Git log's lanes, a timeline's tags) are the six `-lane-*` ladders, none of them a state's; `StyleContrastTest` pins the ratios, and only it computes one: an FX test checks
  which colour a node took, never a contrast (ICON-14).
- **Failures** go to the error channel. A message whose key is `status.…Failed` / `…Error` is routed
  there automatically wherever it is reported (`StatusSeverity`); `…cannot…` / `…invalid…` are warnings.
  Name new failure keys accordingly, or call `setError`. The name decides, with no list of exceptions: a
  message that mentions a failure without being one is named for what it says
  (`status.testrunner.filterNotPassed` for "Showing failed tests only").
- **Native dialogs** are created through `Dialogs.styled(new Alert(…))`, at the point they are built
  (`DialogsSourceTest` scans for one that is not): a dialog has its own scene and does not inherit `app.css`.
  `styled` also gives every dialog one button order on every OS, Cancel left of every action, and words the
  stock OK, Cancel, Yes, No, Apply and Close from the message catalog instead of the JVM's locale.
- **A question before something is lost** (removed, deleted, discarded, overwritten, reset, a running program
  ended, a command that cannot be taken back) goes through `Confirm.ask(owner, title, message, verb)`: the
  confirming button carries the action's own verb from the catalog (`confirm.action.delete`, …), never OK or
  Yes, in red, and Cancel is the default button, so Enter keeps what the user has. A question that needs a
  layout of its own (a checkbox, a third answer) builds its dialog with `Dialogs.action(verb)` and
  `Dialogs.cancel()` and calls `Dialogs.destructive(dialog, action)` once its buttons are final; where it also
  offers a safe action (Save beside Discard), `Dialogs.defaultTo(dialog, safe)` makes that one the default.
  Use `Dialogs.cancel()`, not `ButtonType.CANCEL`, beside a named action. A removal that can be taken back
  (a plain bookmark toggle) asks nothing. In a test, `Confirm.answerWith(question -> true)` answers without
  showing a dialog (reset it with `null` afterwards), and a shown dialog is answered by button role
  (`FxDialogs`), never by looking up a stock `ButtonType`. `ConfirmAnswers.cancelling()` /
  `ConfirmAnswers.confirming()` do the same for a `try` block and keep what was asked, so a test asserts the
  words and that one removal asked once. A question whose words have a count, a choice or a name is built by a
  static function that returns the `Confirm.Question` (`DebugPanel.removeAllWatchesQuestion(int)`), asked only
  when something would be lost, from the one method every entry point of the removal shares.
- **Every dialog that is answered with a button is shown through `Dialogs.showAndWait(dialog)`**, never through
  its own `showAndWait()` (CONF-12, Pauta 6.2.0), errors and information included. `DialogShownThroughHookTest`, a
  guard, reads the source for one that is not, and counts the form dialogs that keep their own call (fields and a
  result of their own, a text prompt). With no hook set the method is `dialog.showAndWait()`. In a test,
  `Dialogs.answerWith(asked -> …)` answers instead and no window opens: the hook is given `Dialogs.Asked` (title,
  header, content text, and each answer in order with its label, its `ButtonData` role, whether it is the default
  button and whether it is red) and returns one of those answers, or `null` to close the dialog as Escape does.
  The caller gets that button's own `ButtonType`, so a result compared with `==` works the same. `Asked` also
  carries the dialog, for a test that has to tick a check box the caller reads afterwards.
  `DialogAnswers.pressing(role)`, `.pressing(label)`, `.closing()` and `.with(function)` do this for a `try` block
  and keep what was asked; they answer `Confirm` questions too, unless `ConfirmAnswers` is answering those. The
  hook is a test seam: nothing in `src/main` sets it. `FxDialogs` stays for a test of the shown window itself
  (focus, the drawn order of the buttons) and for the form dialogs. A dialog that must not block its caller (one
  asked while the windows are still being restored, or beside an editor that stays usable) is shown through
  `Dialogs.show(dialog, onResult)`, never its own `show()` with an `onHidden` of its own; the guard reads for
  `show()` on a variable the file declares as a dialog. With the hook set it shows nothing either: the hook is
  asked at once and `onResult` gets the answer on a later pulse (`Platform.runLater`), because a shown dialog
  also answers only after `show()` has returned, so a test drains the FX thread before it asserts the outcome.
- **The words of a question before a destructive action come from pure code.** Every such question, asked through
  `Confirm.ask` or in a dialog of its own, takes its title, header, text and button labels, with every count, name
  and list in them, from a static function of its class that needs no dialog and no toolkit: it returns a
  `Confirm.Question` (one action and Cancel) or a `Confirm.Choice` (several answers, a Cancel worded for the
  question, no text, or no title), as `BookmarkCoordinator.removeQuestion(line)`,
  `CloseCoordinator.unsavedQuestion(title, saveKey)` and `ExternalChangePrompt.question(fileName, dirty)` do. A call
  site passes that value on (`Confirm.ask(owner, removeQuestion(line))`, `git().confirmDestructive(question)`,
  `settings.askBeforeLoss(question)`) and never words the question in the call. The code that builds a dialog of
  its own reads the words from the value. `ConfirmWordsTest` calls every such function; a new
  one gets a case there, and a test that answers the question through `DialogAnswers` and asserts that only its
  action acts.
- **A small, frequent removal records an undo instead of asking** (CONF-01, Pauta 6.2.0): one watch, a breakpoint
  that carries details, a key binding, a dictionary word. The one method every entry point of the removal shares
  calls `host.removalUndo().removed(removedSentence, restoredSentence, restore)`
  ([`RemovalUndo`](../src/main/java/com/editora/ui/RemovalUndo.java)): the window's status bar says the sentence and
  that Undo Last Removal (`edit.undoRemoval`) takes it back, and the command runs `restore` on the newest of the
  window's twenty. Both sentences are whole sentences from the catalog, one pair per removal. `restore` returns
  whether it put the thing back, and it is written to be safe when the world moved on:
  - it goes through the model or store the removal went through, so everything that listens hears it;
  - it returns `false`, changing nothing, when its place is gone or taken by something made since (a closed tab, a
    line that reads something else, a key that runs another command, another breakpoint on the line), and never
    throws;
  - what comes back is what was removed: same index where the list has an order, same typed details;
  - it holds a buffer through a `RemovedLine` (a weak reference, the whole-file line and the line's text), never
    directly: the list outlives a closed tab. The list is the window's, never static, and is emptied when the
    window closes.

  A removal the same key undoes (a plain breakpoint or bookmark) records nothing; a removal by the program (a
  temporary breakpoint that was hit: `EditorBuffer.dropBreakpoint`) is not the user's and records nothing either.
- A row that can run out of width **wraps** (`WrapRow`, `SettingRowPane`) rather than ellipsizing a label
  or a button to "…"; check German at 1024 px.

## Sizes follow the UI zoom

The UI zoom (`Settings.uiZoom`, 80–200%) scales the whole interface, and it can only scale a size it is told
about. [`UiZoom`](../src/main/java/com/editora/editor/UiZoom.java) has both halves.

- **Stylesheets are written at 100%, in pixels or bare numbers.** At any other zoom every length in a sheet
  is multiplied (`UiZoomCss`: paddings, radii, font sizes, minimum and maximum sizes, a shadow's radius and
  offsets; a 1 px border stays 1 px; `em` and `%` are relative already). A scene or a node takes a sheet
  through `UiZoom.sheet(url)`, never by its bare URL, and the theme's user-agent sheet through
  `Themes.userAgentStylesheetFor`. A zoom change re-points the sheets of every open window, and a window is
  re-pointed as it shows, so a sheet added by its bare URL is caught late rather than never.
- **A size the Java code fixes goes through `UiZoom`**, never a plain `setPrefWidth(280)` or
  `new Insets(8)`: `UiZoom.padding(node, 8)`, `UiZoom.spacing(new HBox(a, b), 6)`, `UiZoom.prefWidth(node,
  280)` and the other shortcuts, or `UiZoom.follow(node, () -> …)` with `UiZoom.px(n)` inside for anything
  else (a margin, a fixed cell size, an image's fit size, an inline style through `UiZoom.style`). They set
  the size now and again whenever the zoom changes. A follower is keyed by its place in the code, per node:
  in a loop over one node, pass a key (`UiZoom.follow(grid, column, () -> …)`).
- **Not scaled:** what is not a length (`0`, `-1`, `Double.MAX_VALUE`, `USE_PREF_SIZE`, percentages, column
  counts), what is measured from another node or the screen, what comes from saved state (window geometry,
  split positions, a Project Map card's place and size), and content with a zoom of its own: the editor's
  text and everything drawn in the editor font, a terminal's grid, the Markdown preview's own zoom.
- **Paper stays at 100%.** A scene that lays a page out for print or export is pinned with
  `UiZoom.pin(scene)`: it keeps the 100% sheets whatever the zoom, or a page paginated at one size would be
  drawn at another. The Print Preview window follows the zoom like every other one (WIN-12); only the page it
  shows is paper, drawn in a `SubScene` pinned with `UiZoom.pin(subScene)`, whose root carries the 100% sheets
  and whose user-agent sheet is the theme's 100% one. Its "100%" draws a point as one pixel times the UI zoom,
  so the page is as large as the text around it; what is printed is the page as paginated.
- The text zoom (`Settings.fontZoom`, the editor's font) is a different setting with its own three commands;
  the keymaps bind Ctrl/Cmd with `=`, `-` and `0` to it, and the UI zoom's commands ship unbound.

## Which operating system

[`com.editora.base.Os`](../src/main/java/com/editora/base/Os.java) is the one class that reads `os.name`. Every other
class asks it: `Os.isWindows()`, `Os.isMac()`, `Os.isLinux()`, or `Os.current()` for the `Os.Kind` to pass on.

- **Never read `os.name` anywhere else**, and never infer the OS another way: a path separator compared with
  `'\\'` or `';'`, an environment variable only one system sets. `OsTest` scans the sources for both.
  (`File.pathSeparator` used to split a `PATH` is its proper use, not a test for the OS.)
- **A pure function that depends on the OS takes an `Os.Kind`**, not a name to parse
  (`Trash.forPlatform(Os.Kind, …)`, `ElevatedSave.supportedOnOs(Os.Kind)`), so its test passes the kind and
  runs on any machine. The caller passes `Os.current()`.
- **Ask when the answer is needed.** A `static final boolean MAC = Os.isMac()` holds the OS the class loaded
  under, which a test that changes the override afterwards will not see. Keep one only for a hot path, and
  never to decide what is registered, shown or offered.
- **Tests run as any OS** with `Os.override(Os.Kind.MAC)` (reset with `null` in `@AfterEach`), or a whole run
  with `-Deditora.os=mac`. `SameOnEveryOsFxTest` builds a window as each of the three and checks that the
  commands, the menu bar and the Settings rows are the same: a command, a menu row or a setting is never
  added inside an OS check. Where the OS cannot serve one, it stays, disabled, and says why: the command's
  reason comes from `Chrome.osReason(id, os)` (which the palette and the menu bar both read, ahead of any
  feature gate), and its Settings control calls `setDisable` with the reason in the row's note. Save as
  Administrator on Windows is the worked example.
- For display (About, Doctor, a problem report) use `Os.description()`, or `Os.name()`, `Os.version()` and
  `Os.arch()`.

## Config and schema

Preferences live in `settings.json` (`Settings`, a Jackson POJO); session state in
`workspace-state.json` (`WorkspaceState`); other stores in their own JSON files. See
[architecture.md](architecture.md#multi-window-model) for the `SharedConfig`/`ConfigManager`
split.

**When you change a config schema** (add/rename/restructure a field in any versioned file):

1. Bump that POJO's `SCHEMA_VERSION` constant (`Settings`, `WorkspaceState`, `BookmarkStore`,
   `ProjectManager.Index`, `RecentFiles`, …).
2. Add a `v→v+1` entry to that file's `steps` map in
   [`config/migration/ConfigSchema.java`](../src/main/java/com/editora/config/migration/ConfigSchema.java).
   A purely additive field uses `ConfigMigrations::identity` (additive-identity); the new field
   just defaults.
3. A file newer than the running build is backed up to `<name>.v<n>.bak` and defaults are
   loaded — an older Editora never clobbers a newer config. The read path, version stamping,
   and downgrade backup are automatic once the step is registered.

If you add a Jackson-serialized type, remember the `opens com.editora.<pkg> to
com.fasterxml.jackson.databind;` in `module-info.java`.

## Code style: Palantir Java Format via Spotless

All Java is auto-formatted with [Palantir Java Format](https://github.com/palantir/palantir-java-format)
(a 120-col google-java-format fork) through the `spotless-maven-plugin`.

- **Run `mvn spotless:apply` before committing.** `spotless:check` runs at the `verify` phase,
  so `mvn verify`/`package`/CI fail on unformatted code. The `mvn javafx:run`/`compile` dev
  loop is left untouched.
- Import order: JDK (`java`/`javax`) → `javafx` → third-party + `com.editora` → static last.
  Longest-prefix wins, so `javafx` is not swallowed by `java`.
- Escape hatch for hand-aligned code: wrap it in `// spotless:off` … `// spotless:on`.
- **Format on JDK 25.** Spotless runs Palantir inside Maven's own JVM, and Palantir reads a javac
  internal (`JCCompilationUnit.endPositions`) that JDK 27 removed
  ([JDK-8372948](https://bugs.openjdk.org/browse/JDK-8372948)); on JDK 27 every file fails with a
  `NoSuchFieldError`. The repo pins JDK 25 twice: `.jkit.toml` for jkit (`jkit sync`, or
  `jkit exec -- ./mvnw …`) and `.sdkmanrc` for SDKMAN (`sdk env`). A newer JDK still builds the app
  (Pauta PLAT-01): on JDK 26+ the `formatter-needs-jdk25` profile turns the format check off, so `verify`
  passes without it, and CI's format check runs on JDK 25. `mvn spotless:apply` is a direct goal that the
  profile does not reach, so run it on JDK 25 yourself. Drop the pins and profile once a Palantir
  release fixes both [#1785](https://github.com/palantir/palantir-java-format/issues/1785) (this field,
  fix in PR [#1786](https://github.com/palantir/palantir-java-format/pull/1786)) and
  [#1799](https://github.com/palantir/palantir-java-format/issues/1799) (JDK 27 also breaks formatting
  local `var` declarations).

## Null annotations: JSpecify, checked by NullAway

Packages opt in one at a time. A package whose `package-info.java` says `@NullMarked` is checked by
[NullAway](https://github.com/uber/NullAway) (an Error Prone plugin) during the main compile. `mvn compile`
then fails on any null that can reach a type not marked nullable. Unmarked packages and libraries are trusted
and not checked.

- **A new package starts `@NullMarked`.** Give it a `package-info.java`:

  ```java
  @NullMarked
  package com.editora.example;

  import org.jspecify.annotations.NullMarked;
  ```

  `NullMarkedPackagesTest` fails for a package that is neither marked nor listed in
  `src/test/resources/com/editora/packaging/unmarked-packages.txt`. That list held the packages written
  before the rule and has been empty since 2026-10-20, when `ui`, the last of them, was marked. Keep it empty:
  the test also fails when a listed package is marked or deleted and its line is still there.
- **In a marked package everything is non-null unless it says `@Nullable`** (`org.jspecify.annotations`).
  Mark what really may be null: a field set later, a parameter callers pass null to, a "not found" return.
  JSpecify annotations are type-use, so they go next to the type: `private @Nullable Foo foo`,
  `Outer.@Nullable Inner`, `byte @Nullable []` (the array may be null), `List<@Nullable String>`
  (its elements may be).
- **Prefer a shape that is not null over `@Nullable`** when the null is an accident of the code, not
  part of its meaning. Pass a value as a parameter instead of re-reading a nullable field
  (`SingleInstance.startAcceptLoop`). Narrow a type with `instanceof` (`JvmDebugAdapter.variable`). For state
  that must exist by the time it is used, write an accessor that fails with a clear message
  (`JvmDebugAdapter.vm()`).
- **NullAway does not follow a boolean that holds a null check.** After
  `boolean kotlin = name != null && name.endsWith(".kt"); if (kotlin) …`, `name` still counts as nullable.
  Write the check inline.
- **Every package is marked** (since 2026-10-20). They were marked in layers: nine pilot packages, then the
  58 smaller ones, then `editor`, then `ui`. A package added later starts marked, so nothing needs migrating.
  A real bug found on the way got its own fix; behaviour did not change otherwise.
- **An object finished by a method after its constructor** marks that method `@Initializer`
  (`com.editora.ui.Initializer`; NullAway honours any annotation of that name). A field the method always
  assigns then counts as non-null, as if the constructor had set it. `MainController.init` (FXMLLoader builds
  the controller, `WindowManager` calls `init` straight after), `NavigationCoordinator.setupJumpPickers` (which
  `init` calls) and `SettingsWindow.build` (the window builds its controls on first show; the methods that can
  run earlier check first) use it, as do the Settings page classes' `buildControls` (which `build` calls). It is a
  promise NullAway cannot check, so keep it to that lifecycle; a field set by a setter or a later step stays
  `@Nullable`. Fields injected by FXML (`@FXML`) are not checked
  for initialization (`ExcludedFieldAnnotations`).
- **JavaFX returns null more often than it looks**: `Node.getScene()`, `Scene.getWindow()`, `Control.getSkin()`,
  `Node.getParent()`, a selection model's selected item, a `ComboBox` value. Guard where the value is used.
- **Watch for over-wide annotations.** One `null` passed to a method that hands its argument back unchanged
  makes the result `@Nullable`, and then every reader of it. When many dereferences of one value are
  flagged, look at where the null comes from before guarding each one (`ProcessRunner.Result.err` was
  never null; a helper's parameter only looked as if it could be). When a caller has a null for a parameter
  that does not take one, make the parameter `@Nullable` only if the method already copes with null (it
  checks, or hands the value on to something documented to take null); NullAway then checks that it does.
  Otherwise check at the caller. Widening one method after another until the error moves out of sight is
  how a whole API turns `@Nullable`.
- **Native bindings are `@NullUnmarked`.** A JNA `Library` interface or `Structure` follows the C API's
  nullness, so mark the binding type `@NullUnmarked` instead of annotating every pointer
  (`secrets.LinuxSecretServiceStore`). The Java field that holds a library that may not have loaded is
  `@Nullable`. A `loaded()` accessor that throws hands each method a non-null local.
- **Never suppress.** `src/main` has no `@SuppressWarnings("NullAway")` (Pauta QUAL-02), and the guard test
  `NullAwaySuppressionTest` keeps it that way. Mark what may be null `@Nullable`, or restructure until NullAway
  can prove it: `RecoveryCodec.decode` gives a hand-edited header's missing title and window a value, and
  leaves `RecoveryRecord.charset` and `lineEnding` `@Nullable` because their readers already handle null.
- **Plumbing.** Only NullAway runs (`-XepDisableAllChecks -Xep:NullAway:ERROR`), and only in the main compile,
  not on tests. `.mvn/jvm.config` exports the javac internals that Error Prone needs. JSpecify is a `provided`
  dependency read through `requires static org.jspecify`, so nothing ships. It runs on JDK 25 and JDK 27.
  Cost of a clean `mvn -DskipTests compile` (two runs each): about 9.5 s with no package or nine marked,
  11.5 s with all but `ui` and `editor` (2026-10-19), 12.3 s with all but `ui`, and 14.2 s with every
  package (both 2026-10-20; 12.2 s for the previous layer on the same run).

## Worktrees: one per task

This repo is worked on by multiple sessions in parallel. **Each task gets its own
`git worktree`** so sessions don't share a working tree:

```
scripts/worktree.sh new <branch>     # creates ../Editora-worktrees/<slug> off origin/master
scripts/worktree.sh list
scripts/worktree.sh rm <branch>      # after merge; keeps an unmerged branch unless --force
```

**Never `git checkout` a different branch in the main checkout** while other sessions may be
active — keep it on `master` and operate on a worktree by path. Spawn subagents with
`isolation: "worktree"` for the same reason.

## Tests

Prefer extracting a **pure decision helper** and unit-testing it (fast, no toolkit) over
testing through the UI. Real controller behavior is covered by the headless-FX harness. See
[testing.md](testing.md). `mvn verify` enforces JaCoCo per-package line-coverage floors on the
well-covered pure packages — when you raise a package's coverage, ratchet its floor up.

Before a push, run the narrow tests for the change and the guard tests (`mvn test -Dgroups=guard`), then
open the pull request and move on without waiting for CI
([testing.md](testing.md#guard-tests), [`AGENTS.md`](../AGENTS.md)).

## Docs in the same PR

A feature PR updates `CHANGELOG.md` and `TODO.md` in the same change, not as a follow-up.
A changelog entry goes under `## [Unreleased]`, in `### Added`, `### Changed`, `### Fixed` or
`### Removed` (`### Deprecated` and `### Security` too, and no headings of our own), and opens with a bold
one-line summary written for users (`- **…**`); `ChangelogFormatTest` checks the shape (REPO-02, Pauta
6.2.0). The user guide lives in [`../user-docs/`](../user-docs/README.md), which the website copies and release
builds ship (DOCS-02 asks for it in the website repo; `pauta.json` records the exception); feature pages and news
live in the website repo.
**This `docs/` folder is for developers**: no page here tells a user how to install or use something, even in one
section.
A guide explains what is true now; a dated review, measurement or plan goes under
[`reference/`](reference/README.md) or with its evidence in `artifacts/` (DOCS-14). `README.md` is a short landing page that points at the website: it does not carry a
feature catalog, so change it only when its highlights, install, build, command-line or
configuration facts change. Keep `AGENTS.md` concise and operational. Put durable explanations in the
focused guides and preserve established implementation detail in the
[reference catalogs](reference/README.md).

## Source file size

Keep production Java files below 10,000 lines, enforced by `SourceFileSizeTest`. This is an upper
bound; prefer small classes with cohesive responsibilities. Extract feature state and behavior
behind explicit callbacks before a file approaches the limit. See [window coordinators](subsystems/window-coordinators.md).
