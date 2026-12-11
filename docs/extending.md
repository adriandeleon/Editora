# Extension cookbook

Step-by-step recipes for the things you'll add most often. Each follows the same spirit:
register through the right system, keep the `editor`/`completion` packages free of `ui`, add
i18n in every catalog, and don't regress the [hot paths](performance.md).

Identifiers (class names, field names) are accurate at the time of writing — grep to confirm
against the current code.

- [Add a command](#add-a-command)
- [Add a setting](#add-a-setting)
- [Add an LSP server](#add-an-lsp-server)
- [Add a DAP adapter](#add-a-dap-adapter)
- [Add a language / TextMate grammar](#add-a-language--textmate-grammar)
- [Add a tool window](#add-a-tool-window)
- [Add a Canvas overlay](#add-a-canvas-overlay)
- [Add an in-scene card at a line of text](#add-an-in-scene-card-at-a-line-of-text)
- [Extract a feature coordinator](#extract-a-feature-coordinator)

---

## Add a command

1. **Register** in `WindowCommandRegistrar.registerCommands()`:
   ```java
   registry.register(Command.of("edit.myThing", this::myThing));
   ```
   `Command.of(id, runnable)` resolves its title lazily from `command.<id>` and its palette
   description from `command.<id>.desc`.
2. **i18n** — add `command.edit.myThing` and `command.edit.myThing.desc` to **every catalog**
   `messages*.properties` catalogs.
3. **Keybinding (optional)** — add a chord → id mapping in the bundled keymap JSON under
   `resources/com/editora/keymaps/`. Emacs is single-file (`emacs.json`); the GUI keymaps ship
   a base `<name>.json` (Ctrl) **and** a `<name>.mac.json` (Cmd). Chord tokens are exactly what
   `KeyDispatcher.chord()` emits, modifiers in canonical order `C- M- Cmd- S-`. `KeymapsTest`
   guards parse, valid command ids, token order, and base↔`.mac` parity.

The palette and the keybinding editor populate from `CommandRegistry.all()`, so a registered
command appears automatically. Never add a user-facing action that bypasses the registry.

## Add a setting

A setting is a `Settings` field **plus** a Settings-window control **plus** a palette command.

1. **Field** in `config/Settings.java` with getter/setter; bump `Settings.SCHEMA_VERSION` and
   add an additive-identity step in `ConfigSchema` (see
   [conventions.md](conventions.md#config-and-schema)).
2. **Settings UI** — a control on the relevant page (in `SettingsWindow` or the page's own `Settings*Page` class), wired through the
   live-apply path (each control writes the field then `apply()`). A text field goes through
   `commitOnEnterOrBlur` (Enter, focus loss or closing the window), never a `textProperty` listener: a
   save, a re-apply in every window and a probe per keystroke act on half-typed values. An on/off
   setting is a `checkRow` (a switch row), not a bare `CheckBox`.
3. **Palette command** — a `view.toggle*` (for a flag) or a prompt/picker (for a value) that
   flips the same field, `requestSave()`s, re-applies the feature, and calls
   `SettingsWindow.syncAll()`. Reuse `toggleSetting`/`promptIntSetting`/`chooseSetting`, or add the setting as
   an item of its page's command in `ui/SettingCommands.java` (`terminal.changeSetting`, `lsp.changeSetting`,
   …), which lists the page's settings by their rows' names. `EverySettingHasACommandFxTest` changes every
   control of every row and runs every setting command, and fails on a row whose setting no command writes
   (SET-06, Pauta 6.2.0).
4. **i18n** for the command + the Settings label.

## Add an LSP server

The registry is server-centric — one session per `(serverId, root)`. Adding a server is data,
not new logic:

1. A `ServerDef` in [`lsp/LspServerRegistry.java`](../src/main/java/com/editora/lsp/LspServerRegistry.java):
   the command tokenization, the language ids it serves, and its root markers.
2. The server id in `LspCoordinator.SERVER_IDS` and its four per-server switches (enabled, command, set
   enabled, set command); `LspCoordinatorServerIdsTest` checks the list.
3. The served language id(s) in `EditorBuffer.LSP_LANGUAGES` (kept in sync with the registry;
   `isLspLanguage()` reads it).
4. A `Settings.lspSupport`-style per-server `…LspCommand` + `…LspEnabled` pair, and an entry in
   `SettingsLspPage.lspServerUis()` (the LSP page is data-driven over that descriptor list), plus the
   `settings-controls.properties` rows, a schema bump with an additive migration, and the i18n keys in
   every catalog — including `settings.lsp.lang.<id>`, the server's name in the page's Language picker.
5. An installer, if it has one: `InstallCatalog.serverInstall` (`ARCHIVE` for a per-OS binary,
   `JVM_LSP_JAR` for one pinned jar run with `java -jar`, `JVM_LSP_ZIP` for a jar bundle — plus any
   pinned jars the bundle leaves out (`InstallCatalog.jvmLspExtraJars`, SHA-256 checked) and a
   post-install request through `JvmLspSmoke` so a server that starts but cannot answer is not installed;
   its detection (`LspManager.available(serverId, command)`) then checks the folder, not just `java` —
   `PINNED_SERVER` for a pinned per-platform distribution too big to hold in memory — streamed to disk,
   hash-checked, unpacked by `tar`, and announced with its size before it starts — `PINNED_TOOL` with a
   `pinnedTool` recipe for a per-OS binary pinned by SHA-256, as clojure-lsp is, `COURSIER_LSP` for a server
   published only as Maven artifacts — a pinned coursier resolves it, as for Metals), and the persist case in
   `InstallCoordinator.applyServerCommand`. A server run by `java` gets the Settings JDK
   through `JvmServerCommand.withJdk`. An installer of an exact release also gets a `PinnedVersions` entry, so
   its install leaves a receipt and Doctor offers Update once the pin moves
   ([installed versions](subsystems/lsp-and-dap.md#installed-versions-pins-receipts-and-floors)); a fingerprint
   for installs from before receipts is optional.

`LspManager.configure(enabled, Map<serverId, command>)` is map-based, so it never needs a
signature change. If the language has no bundled grammar, also do
[Add a language](#add-a-language--textmate-grammar).

## Add a DAP adapter

Mirrors the LSP recipe. Each language is a profile in
[`dap/DebugLanguages.java`](../src/main/java/com/editora/dap/DebugLanguages.java)
([`DebugLanguage`](../src/main/java/com/editora/dap/DebugLanguage.java): `Kind` = `JDTLS` / `STDIO` / `SOCKET` / `JVM` /
`LANGUAGE_SERVER` / `EXTERNAL`, launch type, adapter id, availability, exception filters, hosted start command,
remote host, "unavailable" message), which [`dap/DapServerRegistry.java`](../src/main/java/com/editora/dap/DapServerRegistry.java)
answers from; `languageIdsForDebug()` gates the breakpoint gutter + debug commands, an adapter with settings of its
own (a switch, a command or path) is a binding in `ui/DebugAdapterSettings`, and the Settings → Debugging page is
data-driven over `SettingsDebugPage.debugAdapterUis()`.

Both pages show one language at a time: `SettingsLanguagePicker` adds a Language picker and one holder per server or
adapter, of which only the picked one shows; the cards every language shares sit above them on Language Servers and
below them on Debugging (its shared cards are long, and above them the picker was out of sight). A card for one
language goes in that language's holder (Go's Goroutines card sits with the Go adapter); a search ignores the pick
and shows every holder with a hit.

An adapter that is its own program (Delve, CodeLLDB, lldb-dap) is `Kind.EXTERNAL`: its profile's
[`ExternalAdapter`](../src/main/java/com/editora/dap/ExternalAdapter.java) names the command and the transport (its
standard streams, a port passed as `{port}`, or a port it announces, matched by a pattern), and
`DapManager.configureExternal` / `startExternal` find it, start it and send the `launch` the language shapes
(`ExternalAdapter.launchRequest`). Go is the worked example: the `GO` profile (Delve, announced port),
`dap/GoLaunch` for its requests, a `DebugAdapterSettings` binding and a `SettingsDebugPage` card, and
`CompiledDebugLaunch.debugGoFile` for F5. Rust adds a build first: `dap/RustLaunch` plans Cargo's build and picks the
executable from its JSON messages (`CompiledDebugLaunch.debugRustFile`). C# (`dap/DotnetLaunch`) is the same shape on
netcoredbg, and an adapter Editora installs is found through an `dap/InstalledAdapter` (its install folder, the VS
Code extension that ships it) and a pinned `InstallCatalog` recipe. Ruby's rdbg is the program itself: its file goes
after the adapter's command (`startExternal`'s `adapterTail`). PHP's adapter is a `.js` file, run on Node.js, and its F5 is a `DebugCoordinator` part of its own (`ui/PhpDebugLaunch`, planned by `run/PhpApps` as Run File is). Dart's file picks one of two profiles (`dap/DartLaunch`: `dart debug_adapter`, or
`flutter debug_adapter` when its pubspec makes it a Flutter app's), and its F5 is a `DebugCoordinator` part of its own
(`ui/DartDebugLaunch`). An
adapter needs no code at all when the user
declares it in `debug-adapters.json` (`dap/CustomAdapters`): its command, transport, languages and F5 template. Java rides the jdtls session; Python (debugpy) is stdio;
JavaScript (vscode-js-debug) is a socket; its local server loads a watchdog first (`dap/JsAdapterWatchdog`, `node --require`) that ends it when Editora's end of its stdin closes, so a killed Editora or test JVM leaves no server behind. External adapters are never bundled — they're located by
`dap/DebugAdapterLocator` and installed by the `scripts/install-*.sh` helpers.

A JVM language other than Java (Groovy, Kotlin, Clojure) uses `Kind.JVM`: Editora's own JDI adapter
([ADR 0018](decisions/0018-jvm-debug-adapter.md)). Adding one is a `run/JvmScriptRun` entry (its tool and
where its launcher takes JVM options: a variable such as Groovy's and Kotlin's `JAVA_OPTS`, or an argument
prefix such as the Clojure CLI's `-J`, which the adapter's launch request carries as `jvmOptionPrefix`), a
`run/JvmTools` entry (and its SDKMAN candidate when that is named otherwise), a `DebugLanguages` profile (its
exception filters included), its `RunScan` branch, its runtime-internal packages in `JvmSourceMap.stepFilters`, and, when its classes' names are not the source's, a `JvmSourceMap.frameName` case. A language whose
files run under more than one tool decides per file in `JvmScriptRun.launch` (Clojure: `run/ClojureRun` picks the
Clojure CLI, Leiningen or Babashka, the folder and the command line). A language whose files are compiled before
they run (a Kotlin `.kt` program) plans the compile itself (`run/KotlinRun`, `run/KotlinBuild`), runs it as a
`BeforeLaunchStep.Command`, and starts `java` with the agent on its command line (`jvmOptionsInArgv`). An attach
to a build's JVM anchored at such a file goes to the same adapter (`DebugCoordinator.jvmAdapterLanguage`). A
tool that takes JVM options on its command line rather than in a variable (Scala CLI's `--java-opt`) answers
`JvmScriptRun.takesJvmOptionsInArgv` and puts `JvmScriptRun.AGENT_ARGUMENT` where the agent goes; a language
whose packages need not follow folders says so in `JvmSourceMap.packagesFollowFolders`, and its breakpoints bind
by file name.

An adapter that the language's **server** starts on request is `Kind.LANGUAGE_SERVER`: the start command and its
arguments go in its profile (`hostedStartCommand`: Metals' `debug-adapter-start`) and
[`dap/HostedDebugAdapter`](../src/main/java/com/editora/dap/HostedDebugAdapter.java), which also reads the reply's socket; `JvmSessions.startHosted` does the rest. A file the
server does not debug can fall back to another kind (the profile's `fallbackKind`). jdtls keeps its own
`JDTLS` path, since Java's launch is resolved by the client first.

## Add a build tool

A `BuildTool` constant ([`build/BuildTool.java`](../src/main/java/com/editora/build/BuildTool.java)): its id,
display name, default command, marker files, `view.toggle…Support` command id, Settings accessors and console
style, with `parse` (the marker file → a `BuildActionsProvider` and a label) and `executable` (a wrapper, the
Settings override, or the tool on PATH). Then add it to `BuildTool.enabled()`, a toolbar glyph in
`BuildCoordinator.iconFor` (`IconsFxTest` renders each), the `…Support` + `…Command` Settings fields with a schema
bump and the `buildToolChecks`/`buildToolCommandFields` rows in `settings-controls.properties`, a case in each
`test/` switch over the tool (`TestRunRecognizer`, `TestResultParsers`, `TestSourceLocator`, `TestRun`; a tool
whose test output is not parsed returns false from `isTestRun`), and the `toolwindow.<id>`, `settings.<id>.hint`,
`command.tool.<id>`, `command.<id>.{showActions,runCustom,stop,rerunLast,refresh}` and toggle keys (each with
`.desc`) in every catalog. The Settings page, the tool window and the commands are data-driven from there. The
Clojure CLI, Leiningen and Babashka (`ClojureProjects` reads a `deps.edn`'s aliases and a `bb.edn`'s tasks) are
the latest worked example.

## Add a language / TextMate grammar

A user can add a language without a build: a grammar in the config folder's `grammars/`, an entry in
`languages.json` (`text/UserLanguages`), and a server in `language-servers.json` (`lsp/CustomServers`). Both are
process-wide snapshots the tables below fall back to (`LanguageRegistry`, `GrammarRegistry`, `Commenter`, `Indenter`,
`FoldRegions`, `LspServerRegistry`), loaded at start by `ui/UserLanguageFiles` and again when one is saved. A plugin
brings the same in its `plugin.json` (`plugin/PluginLanguages`, merged beside the user's by `UserLanguageFiles`; see
[plugins](plugins.md#declarative-contributions-no-code)). A language that ships with Editora goes through the recipe
below instead.

A language is a set of small tables, not one class. Each row below is a place a language's id (the
`LanguageRegistry` name, e.g. `scala`) or extension has to appear; leaving one out silently drops that
feature for the language. The Kotlin, Groovy, Scala and Clojure rows are a worked example of the whole
list.

**Recognition**

1. **Grammar** — drop `<name>.tmLanguage.json` under
   [`resources/com/editora/grammars/`](../src/main/resources/com/editora/grammars/), vendored from a
   permissive source (shiki's `tm-grammars` is the usual one), and attribute it in `NOTICE`: source,
   version, any local change, and the "Languages bundled" list. tm4e reads `applyEndPatternLast` as true
   only when it is the boolean `true` (`"1"` is false), and the Joni backend rejects variable-length
   look-behinds; `BundledGrammarsTokenizeTest` compiles every regex and fails on either.
   A grammar with local patches lists them in `NOTICE`; re-apply them when vendoring a new copy (the
   TypeScript and TypeScriptReact guards are `java scripts/GuardTsGrammars.java`).
2. **`GrammarRegistry`** — a `scopeToResource` entry (scope → resource base name) and a
   `mapExtensions(...)` entry (extension → scope). Name-only files (`Dockerfile`, `project.clj`) go in
   `ConfigFileType`, which both registries read.
3. **`LanguageRegistry`** — the same extensions → the language id. `LanguageTablesAgreeTest` fails when an
   extension has a grammar but no language, or the reverse. Shell extensions live in one table,
   `ShellFiles`, that all three read.
4. **Content detection** — a plain-text buffer still gets a language from a shebang (`Shebang.INTERPRETERS`:
   interpreter → representative extension) or a vim/emacs modeline (`Modeline.NAMES`).
5. **Markdown fences** — `MarkdownRenderer.INFO_EXT` maps a fence's info string to an extension for the
   preview; the editor's own fence highlighting is a `fenced_code_block_<lang>` rule in
   `markdown.tmLanguage.json`, which already covers most languages.

**Editing**

6. **`Commenter.styleFor`** — line and block comment tokens (`;;` for Clojure).
7. **`Indenter.styleFor`** — the indent `Style`. A language whose blocks are not braces gets its own helper
   beside `PythonIndent`/`ShellIndent`: `LispIndent` (Clojure: by the innermost open bracket) and
   `ScalaIndent` (Scala 3's optional-brace openers, shared with folding). `IndentWindow.enterEdit` must
   hand a style that reads the lines above the caret a back-scan window.
8. **`FoldRegions`** — a `detect` case (the brace walker, or a scanner of its own like `lisp`/`scala`, or
   `ElixirFolds` for `do … end` blocks),
   the `SLASH_STAR_LANGUAGES` block-comment set, and `Syntax.of` for the literal rules (triple quotes, a
   `'` that may not close).
9. **`AutoClose.decide`** — a quote that is not a string delimiter in the language (Clojure's `'` and
   backtick) must not pair. **`StringCase.DASH_OPERATOR_LANGUAGES`** — whether `-` between names is an
   operator (Scala) or part of a name (Clojure, CSS).

**Navigation**

10. **Symbol index** — a rule list in `index/DeclarationRules` (`BY_LANGUAGE`; `braceScoped` when members
    are not nested in braces) and, when its quotes are not C's, a case in `SourceBlanker.blank` (Clojure's
    `'sym` and `\c`, Scala 2's `'symbol`). `DeclarationScannerTest` holds a case per language.
11. **Structure panel** — `StructurePanel.isBraceLanguage` for a brace language. When the grammar emits no
    `entity.name.*` scopes for declarations (Clojure), add a branch to `buildNodes` that builds the outline
    another way (`clojureFormNodes` reads the symbol index). When it names calls as functions too (Dart,
    Elixir), `StructureOutline.scannedOutline` takes the outline's symbols from the symbol index instead.
12. **Stack traces** (JVM languages) — the file extension in `StackTraceLinks.JVM_SOURCE` and the source
    roots in `search/SourceFileFinder.SOURCE_ROOTS`.

**Files and chrome**

13. **Snippets** — `resources/com/editora/snippets/<lang>.json`, the id in
    `SnippetManager.BUNDLED_LANGUAGES` (sorted; `SnippetManagerTest` pins it to the directory), and its
    provenance in `NOTICE`.
14. **New file** — a `NewFileCatalog` row (with a template only when an empty file would be useless).
15. **Icons** — a brand glyph in `FileIcons` (`PATHS` + `keyForLanguage`, Simple Icons are CC0; list it in
    `NOTICE`), and the language in `ProjectMapModel.SOURCE_LANGUAGES` (build files in `CONFIG_NAMES`).
16. **Samples** — a `samples/syntax/` file listed in `samples/README.md`; `SamplesCorpusTest` fails when a
    bundled grammar has no sample.

A grammar that `include`s a `#rule` it never defines loses that construct silently (tm4e skips it, and
`App` silences tm4e's warnings); `BundledGrammarIncludesTest` catches it. Language servers and debug
adapters are separate recipes ([LSP](#add-an-lsp-server), [DAP](#add-a-dap-adapter)).

> **JPMS gotcha:** grammar resources live in the `com.editora.grammars` package, which
> `module-info.java` must `opens ... to org.eclipse.tm4e.core`. Without that, tm4e's
> `Class.getResourceAsStream` returns null at runtime (module path) and grammars silently fail
> to load even though classpath tests pass.

`TextMateHighlighter` tokenizes line-by-line and maps each scope to a `.text.<class>` CSS class
themed in [`styles/syntax.css`](../src/main/resources/com/editora/styles/syntax.css).

## Add a tool window

1. Build a panel that `extends` a JavaFX `Region` (usually `VBox`) and `implements`
   `editor/TabContent`-style `ToolWindowContent`. Keep it in `ui`; route actions back to the
   controller via a small `Actions` callback interface (see `MarkdownLintPanel`, `SearchPanel`).
2. Construct a `ToolWindow` and register it:
   ```java
   myPanel = new MyPanel(actions);
   myToolWindow = new ToolWindow(
           "myId", tr("toolwindow.myId"), ToolWindow.Side.BOTTOM, Icons::myGlyph, myPanel, "tool.myId");
   toolWindows.register(myToolWindow);
   ```
3. Add the `tool.myId` toggle command + a keybinding, and the `toolwindow.myId` i18n key. The command's id
   is `tool.` and the window's id, and it shows the window when it is hidden and hides it when it shows:
   `toolWindows.toggle(tw)`, after whatever it has to do first (test that the feature is on with a status
   line that says why not, refresh the panel). The window's stripe button runs this command
   (`ToolWindowManager.pressStripe`), so the button never opens a panel the command would refuse, and a
   command that only opens leaves the button unable to hide the window. `ToolWindowCommandsFxTest` runs
   every tool window's command twice and fails on one that does not hide what it showed.
4. Use `ToolWindowManager.setAvailable(tw, condition)` for a **transient** hide (e.g. "only in a
   git repo") — distinct from the persisted `setVisible` show/hide preference.

The default `Side` is a default only; each window restores its persisted
`WorkspaceState.toolWindowSides`.

## Add a Canvas overlay

The discipline that keeps overlays off the hot path (see
[performance.md](performance.md#canvas-overlays)). Mirror `MermaidLintOverlay` /
`SpellCheckOverlay`:

- a `final class MyOverlay extends Region` in `editor`, holding a `Canvas`, mouse-transparent,
  `setVisible(false)` until activated;
- subscribe to `area.viewportDirtyEvents()`, `multiPlainChanges()`, and the scroll properties to
  `scheduleRedraw()` (coalesced with a `redrawPending` flag, painted through an `AfterLayoutPaint` so the
  paint runs after the pulse's layout and follows a gutter that changes width);
- `redraw()` clears, then iterates only `firstVisibleParToAllParIndex … lastVisibleParToAllParIndex`,
  using `CanvasGuards` for dimension/paintability checks;
- `setActive(false)` **drops the canvas** (`canvas = CanvasGuards.released(canvas, getChildren())`, which
  puts a fresh 1×1 canvas in its place) so it holds no full-viewport texture: shrinking a canvas does not
  free the texture JavaFX already gave it, and a hidden canvas is never rendered, so only dropping the
  canvas frees it. Hold the canvas in a non-final field and re-add anything you put on it (handlers);
- implement `TabSurface` so `EditorBuffer.setRenderingActive(false)` drops the canvas the same way while
  the tab is in the background, size it with `CanvasGuards.fit`, shrink it with `CanvasGuards.shrink`
  (cheap, keeps the texture) whenever there is nothing to draw (an active feature with an empty list included), and return early from `scheduleRedraw()` in that
  case;
- the data (diagnostics/marks) is **pushed in** by `EditorBuffer`; the overlay only renders.
- implement `SecondaryPane.Followed`: `follower(view)` returns a twin for a split's second view, and
  every setter hands its argument to that twin first (before any "unchanged" early return). The twin
  is created and stacked by `SecondaryPane.follow` — when the split is built, and from
  `attachLazyOverlay` for a lazily attached overlay — so nothing else needs wiring, and the second
  pane cannot be left without the overlay. Stripes, the minimap and the column ruler follow the same
  rule.
- colours come from `OverlayPalette`, not from a `Color.web("#…")` constant: a Canvas cannot be styled
  from CSS, and one fixed colour is too faint on one editor theme or too loud on the other. Call
  `OverlayPalette.track(area, palette -> { colors = palette; scheduleRedraw(); })` in the constructor —
  it re-resolves when the editor theme repaints the background, never per paint.

Attach it lazily: a nullable field, an accessor that calls `attachLazyOverlay(new MyOverlay(area),
Layer.MY_OVERLAY)` on first use (a stripe docked at the right edge goes through `attachLazyStripe`), and a
new constant in `EditorBuffer.Layer` placed where the overlay belongs in the stack — the accessor hands a
late-built overlay the state it missed (the font, the large-file guard, its on/off state). Every setter
that may run before the feature is on guards with `if (on || myOverlay != null) myOverlay().set…`, so
switching a feature *off* on a buffer that never had it builds nothing (`LazyOverlayFxTest` checks every
lazy field stays null through such a sweep). Only an overlay that is on for every buffer by default (notes,
spelling) is built in `installOverlays()`, tagged with `layered(node, Layer.X)`. Then add an
`EditorBuffer.setXxxEnabled`/`setXxxData` pair injected from `MainController`. If it should also
show on the scrollbar/minimap, feed a stripe (`DiagnosticStripe`-style) + a `Minimap` channel.

## Add an in-scene card at a line of text

A card that takes keys is shown through the window's `OverlayHost` ([ADR 0005](decisions/0005-in-scene-overlays.md)),
never as a `javafx.stage.Popup`. One that belongs to a place in the document rather than to a toolbar button
uses `OverlayHost.showAt(card, sceneX, belowY, aboveY, onShown, onHidden)`: the card goes under the line, or
over it when there is no room below, so it never covers what it is about. `GitHunkPopup` is the example —
the anchor comes from `CodeArea.getParagraphBoundsOnScreen` for the part of the hunk that is on screen.

- Set `editora.ownsKeys` on the card; leave `Esc`/the cancel chord and the click-away to the host.
- Do not close the card from an `estimatedScrollY` (or any layout-driven) listener: that property also
  changes while the viewport settles, and the card would close itself as it opens. The host's key and mouse
  events are the only dismissal.
- Run a button's action *after* `overlayHost.hide()`, so focus is back in the editor when it runs.

## Extract a feature coordinator

When a feature's logic bloats `MainController`, pull it into a coordinator behind
[`ui/CoordinatorHost`](../src/main/java/com/editora/ui/CoordinatorHost.java) (the
`LogViewerCoordinator` / `MermaidCoordinator` / `HtmlPreviewCoordinator` pattern):

- a `final class MyCoordinator` in `ui` that owns the feature's service(s) + state and reaches
  the window only through the shared `CoordinatorHost` interface (settings, active/all buffers,
  status, prompts, the overlay host, …);
- `MainController` constructs it with the shared `CoordinatorHost` adapter (`WindowServicesHost`) and keeps
  **one-line delegations** at each call site;
- a fake `Host` in a test makes the coordinator unit-testable without a real window (see the
  `*CoordinatorFxTest`s).

Add to `CoordinatorHost` only the narrow capabilities your coordinator needs; don't hand it the
whole `MainController`.

Keep command IDs and registration order stable during extraction. Move service shutdown alongside
service ownership and retain the controller's lifecycle call. Pass explicit callbacks or existing
renderer coordinators for dependencies outside `CoordinatorHost`; do not expose controller fields.
`ExportCoordinatorFxTest` shows how to replace a native save dialog while testing real exported HTML,
active-buffer switching, filename defaults, and cancellation through the command registry.

For window-specific workflows, use a focused package-private `Host` interface as described in
[window coordinators](subsystems/window-coordinators.md); preserve the public/FXML facade.
