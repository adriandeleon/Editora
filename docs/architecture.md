# Architecture

A map of how Editora is put together, for contributors. This is the orientation doc;
the deeper conventions live in [conventions.md](conventions.md) and
[performance.md](performance.md), and the step-by-step "add an X" recipes in
[extending.md](extending.md).

> The root [`AGENTS.md`](../AGENTS.md) contains operational rules. This guide is the contributor
> orientation, and the [architecture catalog](reference/architecture-catalog.md) preserves the
> exhaustive subsystem history. When documentation disagrees with the code, the code wins.

## What it is

A keyboard-driven, cross-platform programmer's text editor: **JDK 25 + JavaFX 27**, Maven,
a single JPMS module `com.editora` (see [`src/main/java/module-info.java`](../src/main/java/module-info.java)).
The editor surface is a [RichTextFX](dependencies.md) `CodeArea`; standard controls are
themed by AtlantaFX.

## Boot path

1. **`App.main`** ([`App.java`](../src/main/java/com/editora/App.java)) sets
   `java.awt.headless=true` as its very first statement (the SVG-rasterization guard — see
   the note below), installs the debug-log handler + uncaught-exception handler, and handles
   `--version`/`--help`/`--report` before the toolkit starts. `--report` (`com.editora.report`) writes the
   redacted problem report from the session logs — `editora-session.log` and the
   `editora-session.prev.log` that `DebugLog.attachFile` keeps from the launch before — so it works when the
   editor itself will not start; Help → Report a Problem shows the same report in `ReportProblemWindow`. The
   report's system block ends with a `Settings:` line (`report/SettingsSummary`): the choices and switches that
   change what the editor does, and never a path, an address or a key. `--report` reads it from
   `settings.json` without loading the config. It then starts the `config-prefetch` thread,
   probes the single-instance endpoint (a launch may be handed to a running editor and exit), opens
   the prefetch's gate and starts the toolkit. The prefetch only warms (read-only) until the gate
   opens; after it, it loads the shared config, the message catalog, the plugin manifests, the
   session of the window the launch will focus and the readability of its saved entries — see
   [performance.md](performance.md#startup).
2. **`App.start`** takes the prefetched config (or loads inline when there is none), pins a
   classloader (the macOS FXML null-context-classloader fix), reaps orphaned LSP/DAP servers
   from a previous run, holds `perf/AfterFirstPaint` (the startup probes wait for the first
   painted frame), then hands off to **`WindowManager`**.
3. **`WindowManager`** ([`ui/WindowManager.java`](../src/main/java/com/editora/ui/WindowManager.java))
   owns the set of open windows and restores the previously-open window set.
   `buildWindow(...)` is the per-window construction: it loads config, builds the command +
   keymap system, installs the `KeyDispatcher` on the scene, applies the theme, and loads
   `ui/main.fxml` into a **`MainController`**.
4. **`MainController`** ([`ui/MainController.java`](../src/main/java/com/editora/ui/MainController.java))
   is the per-window hub: toolbar, the tabbed `EditorBuffer`s, the status bar, tool windows,
   and the wiring for every feature. Feature workflows belong in focused coordinators; the
   controller should retain window composition and lifecycle wiring rather than accumulate
   feature implementations.

```mermaid
sequenceDiagram
    participant main as App.main
    participant start as App.start
    participant WM as WindowManager
    participant MC as MainController (per window)
    main->>main: java.awt.headless=true  (first statement)
    main->>main: DebugLog.install() + uncaught handler
    main->>main: prefetchConfig() (warm-up), SingleInstance.start(), open the load gate
    main->>start: launch()
    start->>start: takeBootstrap() (claim, config, session log, orphan reap, catalog, plugins, first session, StartupPrep)
    start->>start: pin classloader, AfterFirstPaint.hold()
    start->>WM: launch()  (restore previously-open windows: primary first, the rest one per painted frame)
    loop each window to open
        WM->>MC: buildWindow()
        MC->>MC: registerCommands, KeyDispatcher, theme, load main.fxml
        MC->>MC: setWindowContext(project) + startup(...)
    end
```

### The headless-AWT guard (don't move it)

`App.main`'s first line is `System.setProperty("java.awt.headless", "true")`. SVG
rasterization (badges in the Markdown preview, math via JLaTeXMath) touches Java2D; on macOS
the AWT/Java2D native pipeline contends with JavaFX's Glass/Prism for the single AppKit run
loop, an intermittent deadlock. Headless Java2D rasterizes in software, so it must be set
before any AWT class loads. Keep it first in `main`.

## Multi-window model

Each project (and each "New Window") opens in its own top-level window with its own
`MainController`, `Stage`, `CommandRegistry`, `KeyDispatcher`, and per-window services.
Config is split:

- **`SharedConfig`** ([`config/SharedConfig.java`](../src/main/java/com/editora/config/SharedConfig.java))
  holds app-wide state by reference across every window: the `Settings` object, the
  bookmark/note/breakpoint/connection stores, the user dictionary, the macro store, and the
  `ProjectManager` index.
- **`ConfigManager`** ([`config/ConfigManager.java`](../src/main/java/com/editora/config/ConfigManager.java))
  is per-window and owns only that window's session (`WorkspaceState` + its
  `workspaceStateFile`), delegating everything shared to `SharedConfig`.

So a `config.save()` from any window writes `settings.json` + that window's session file
without clobbering another window's in-memory copy. A settings change in one window
reaches all of them: the Settings window broadcasts via `WindowManager.broadcastSettingsApplied()`,
and a change made by any other command is detected at the shared save and re-applied in the other
windows. See
[config-and-schema](conventions.md#config-and-schema) for the storage details, and the
[config subsystem deep-dive](subsystems/config-and-migrations.md) for the full model.

On the `feat/ade` branch a second window kind, the ADE (an agent sessions window, at most one per app), runs in the
same process over the same `SharedConfig`, the shared session catalog and per-folder project services. It loads
nothing on an IDE-only launch. Its packages add no package cycle: `com.editora.ade` depends on `ui`, and `ui` holds
the window as `ui.AdeWindow` and opens it through the `ui.AdeWindowOpener` service `ade` provides; the session
catalog lives in `session.SessionCatalogs`, kept with `SharedConfig` without `config` naming it. See
[the ADE subsystem](subsystems/ade.md#no-package-cycles) and [ADR 0023](decisions/0023-ade-window-profile.md).

```mermaid
flowchart LR
    subgraph shared["SharedConfig — one instance, shared by reference"]
        direction TB
        S["Settings (settings.json)"]
        ST["bookmark / note / breakpoint /<br/>connection / macro stores"]
        PM["ProjectManager index"]
    end
    subgraph w1["Window A — own MainController + ConfigManager"]
        WS1["WorkspaceState"]
    end
    subgraph w2["Window B — own MainController + ConfigManager"]
        WS2["WorkspaceState"]
    end
    w1 -->|delegates shared| shared
    w2 -->|delegates shared| shared
    WS1 -.->|workspace-state.json| F1[(session A)]
    WS2 -.->|projects/&lt;id&gt;.json| F2[(session B)]
```

## The editor buffer

**`EditorBuffer`** ([`editor/EditorBuffer.java`](../src/main/java/com/editora/editor/EditorBuffer.java))
wraps the `CodeArea` and owns everything per-file: highlighting, the line-number gutter and
fold chevrons (`FoldManager`), the minimap, the overlays (whitespace, spell-check, search,
TODO, lint, diagnostics, …), bookmarks, notes, and the per-feature hooks (LSP, DAP, Mermaid,
completion, snippets). Anything with behaviour, state or I/O is injected rather than imported
— e.g. `setSnippetProvider`, `setCompletionProvider`, `setMarkdownLintValidator`,
`setLspCompletionProvider` — which is what keeps the `editor` package free of `ui`, `lsp`,
`dap`, `git` and `process`. When you add an editor feature, follow that injection pattern. The
buffer's larger feature parts (preview, typing assists, context menu, highlighting, …) live in
package-private classes beside it; see [window coordinators](subsystems/window-coordinators.md).
`EditorBuffer` itself keeps the shared fields and one thin forwarding method per member other classes
call, so its API stays where callers look for it; the bodies are in those `Buffer*` classes, each
built with the buffer: for example `BufferWiring` (the constructor's listeners and `dispose()`),
`BufferLsp`, `BufferGutter`, `BufferOverlays`, `BufferDocument` (loading and whole-document edits),
`BufferDirty`, `BufferLanguage`, `BufferViews` (the split view, font, wrap, minimap) and
`BufferPreviewKinds`. Tests that read a field by name through reflection find it on `EditorBuffer`. The
`editor` package does import `config` and a set of pure parsers directly; the exact list is
pinned by a test — see the [package map](#package-map) below. Sub-packages of `editor` (`editor.lsp`,
`editor.markdown`, …) count as `editor` for that test: the ratchet keys on the first package segment.

A buffer's lifecycle, and why `dispose()` matters (a buffer owns no threads — highlighting and previews
run on shared pools — but `dispose()` bumps the generation guards, unsubscribes, releases preview surfaces
and undo checkpoints, and disposes the RichTextFX areas so a closed tab is collectable):

```mermaid
stateDiagram-v2
    [*] --> Opened: addBuffer / loadInto
    Opened --> Editing: user edits
    Editing --> Editing: debounced highlight + coalesced overlays
    Editing --> Saved: save → writeBuffer
    Saved --> Editing: further edits
    Editing --> Disposed: tab closed
    Saved --> Disposed: tab closed
    Disposed --> [*]: dispose() — shutdownNow() executors + unsubscribe
    note right of Disposed
        Runs on every real close path,
        never on a tab switch.
    end note
```

### Tabs are `TabContent`, not always buffers

A tab's `userData` is a **`editor/TabContent`** (`node()`/`title()`/`icon()`/`closeable()`),
not necessarily an `EditorBuffer`. `EditorBuffer` and `WelcomePane` both implement it, so the
Welcome page is a real tab (and future diff/image/help views can be too). **Every**
`tab.getUserData()` read must go through `MainController.bufferOf(Tab)`, which returns the
`EditorBuffer` or `null` for a non-buffer tab — a raw cast `ClassCastException`s on the
Welcome tab. Tab-switch consumers (status bar, Structure, git, …) must be null-safe.

Editable non-buffer tabs implement `hasUnsavedChanges()`, `unsavedStateToken()`, and
`saveBeforeClose()`. Close All and application quit revalidate these tokens, plus each buffer's path,
version, dirty state, and pending writes, until one complete pass runs without another prompt. A successful
save of an older snapshot therefore never authorizes disposal of newer text typed during the save.

What every tab of the strip gets, whatever it shows, comes from `MainController.addContentTab`:

- **A header that is the title**: the tab's own text stays empty and `TabHeaders.contentHeader` builds the
  graphic (icon, pin marker, title, drag handle). A tab that shows a file, which is any tab `tabPath(Tab)`
  answers a path for (an editor, a restored file not built yet, an image, a PDF, a hex view), has the full
  path as its tooltip; `bufferHeader` then adds a buffer's dirty, read-only, remote and encryption markers.
- **The tab operations in its right-click menu**: `TabContextMenu.buildForContent` gives a non-editor tab
  Close, Close Others, Close All, Close Unmodified, Close to the Left and Right, and for a viewer's file
  Reveal in Map, Reveal in File Manager, Open Terminal, Copy Path and Pin. A tab with rows of its own (a
  terminal's Rename, a preview's Lock) passes them to `installContentTabMenu(tab, rows…)` and they come
  first; never build a tab a `ContextMenu` of its own. An editor's tab replaces the menu with the longer
  `TabContextMenu.build`.
- **Pin** for a tab that shows a file. A tab with no file (Welcome, a diff, a terminal) is not pinned: the
  session saves pins by path and could not bring that one back.
- **Reopen Closed Tab**: `rememberClosed` records the file of an editor's tab with its caret and of a
  viewer's tab without one (`ClosedTabs`, twenty entries, a file listed once). An entry closed as a hex view
  says so, because a text file opened as hex would otherwise come back as text.
- **Git status**: `TabGitStatus.apply` gives the tab the class the Project tree gives the file's row and
  hands `TabHeaders.gitStatus` the status in words, which stays the tooltip's last line across header
  rebuilds, so the color is never the status's only sign.

## Package map

| Package | Responsibility |
| --- | --- |
| `command/` | The keyboard core: `Command`/`CommandRegistry`, `KeymapManager`, `KeyDispatcher`. Every action is a registered command. |
| `editor/` | `EditorBuffer` + the editor surface. A feature's presentation inside the buffer lives in a sub-package named after the feature's core package (`com.editora.X` is the toolkit-free core, `com.editora.editor.X` its presentation): `collab/` (live collaboration), `completion/`, `crypto/`, `debug/` (core `dap`), `fold/` (folding, the line-number gutter, sticky scroll, narrowing), `git/`, `highlight/` (TextMate highlighting, grammars), `http/`, `logviewer/`, `lsp/`, `markdown/` (editing, lint, the 3-mode preview and its images, exports), `minimap/`, `notes/`, `search/`, `spell/`, `structured/` (tree and summary previews), `todo/`, `undo/`. The root keeps the buffer itself and what every sub-package builds on: the overlay layer (`OverlayPalette`, `CanvasGuards`, `AfterLayoutPaint`, `SecondaryPane`, `TabSurface`), `LineMarks`, `MenuIcons`, and the caret and typing helpers. A helper that needs neither the toolkit nor the buffer lives in the core package it serves instead: `editops` (`LineEndings`, `TextNav`, `WholeDocumentEdit`, …), `run` (`CompactSource`), `maven` (`PomFiles`), `config` (`RulerColumns`). |
| `text/` | The toolkit-free text model the editor shares with the features that read or change a document: the LSP value types (`LspTextEdit`, `LspDiagnostic`, `SemanticToken`, `OccurrenceSpan`), search matching (`SearchMatcher`, `CaseFold`), language detection (`LanguageRegistry`, `ConfigFileType`, `Shebang`, `Modeline`, …) and `EncryptedNames`. Depends on nothing in `editor`, so `lsp`, `search`, `crypto`, `template` and `editops` use it without depending on the editor. |
| `fold/` | Where a document folds: `FoldRegions` (brackets, indentation, Markdown and Typst headings, Python, shell, Scala, Elixir, …) and `ElixirFolds`. Toolkit-free, above `text`, `editops`, `markdown` and `typst`, which it reads; `editor/fold/` draws the result. |
| `ui/` | `MainController`, `WindowManager`, `SettingsWindow`, tool-window panels, the in-scene overlays (`OverlayHost`), status bar. |
| `config/` | `ConfigManager`/`SharedConfig`, `Settings` (JSON — `settings.json`, see ADR 0011), `WorkspaceState` (JSON), the stores, and `config/migration/` (schema versioning). |
| `i18n/` | `Messages` — the localized catalog (eleven languages). |
| `lsp/` `dap/` | Language Server / Debug Adapter Protocol integration (lsp4j). |
| `git/` `diff/` | Native-CLI git, the diff/merge viewer. |
| `search/` `todo/` `snippet/` `template/` `completion/` `pdf/` `print/` `mermaid/` `web/` `macro/` `externaltool/` `logviewer/` `editorconfig/` `vfs/` `plugin/` `run/` | Feature packages, each largely self-contained and wired in `MainController`. |
| `http` (library) | The `.http` engine (`com.editora.http`: parsing, environments, variables, scripts, checks, request execution, `editora http`) is the editora-http library, vendored in `m2-repo/` and shared with Arana ([dependencies](dependencies.md#editora-http--the-http-engine-shared-with-arana-m2-repo)); the HTTP Client's UI is `ui/Http*` and `editor/http/`. |
| `base/` | The bottom of the package graph: `Os` (the one reader of `os.name`), `AppInfo` (name, version, build time, the site's addresses), `PautaConformance` and `PathDisplay` (how a path is shown). Depends on no other package but `perf`; everything may use it. The root package holds only start-up (`App`, `StartupPrep`, `Launcher`, `MacOpenFiles`), and nothing depends on it. |
| `process/` | `ProcessRunner` (the only place a subprocess is spawned) + `ProcessRegistry` (lifecycle of spawned servers). `ProgramArgs` splits a typed command line, quote-aware, the way a shell does; `PidMarkStream` reads the pid a shell prints before it runs a command. `ExecTarget` is where a command runs: `ExecTargets.forPath(dir)` answers the local machine for a local (or no) directory and the registered remote engine's target otherwise; `ProcessRunner` dispatches on its working directory. The SFTP engine (`vfs/RemoteFileSystems`) registers an `SshExecTarget` per open connection, which runs each command on an exec channel of that connection's session and can forward a port; it is consulted only while `Settings.remoteExecution` is on (the default) and the user has agreed for that host; features gate on `ui/RemoteExec.runsFor` (see [remote](subsystems/remote.md)). `PosixShell` builds the single command line a POSIX host is sent; a `RemoteProcess` is a `Process` without a local pid or `ProcessHandle`. |
| `collab/` | Live collaboration's toolkit-free core (in progress; `editor/collab/` puts it in a buffer; Collaborate: Share and Join over the network, or Mirror into New Window in one process): `TextOp` (the edit as retain/insert/delete, with transform, compose and invert), `CollabHost` (orders every edit) and `CollabClient` (a guest's in-flight and buffered edits), `Selection` (remote carets carried through edits), `LocalUndo` (one's own undo, rebased past others' edits), the wire messages (`CollabMessage`, `CollabCodec`), the session endpoints over a link (`HostEndpoint`, `GuestEndpoint`, `CollabLink`, `InMemoryLink`, `DocumentPort`), a shared project over one connection per guest (`LinkMux` — a channel per document —, `SessionMessage`, `HostShare`, `GuestShare`, `Resumable`), and what opens a connection (`Frames`, `Handshake`, `Invite`, `InviteBook`). `collab/net/` is the network: TLS with an in-memory pinned certificate (`TlsIdentity`), framed socket links (`StreamLink`), the host's server and admission (`CollabServer`, `HostSession`), the guest's connector and reconnects (`CollabConnector`, `GuestSession`); SSH keys reach it only through `KeySigner`/`KeyVerifier` (`vfs/SshIdentities` provides them). `ui/CollabCoordinator` is the window's Share/Share Project/Join/Admit/status/Follow; `ui/CollabHosting` and `ui/CollabJoined` a window's shared and joined sessions, `ui/CollabShareRules` what of a project guests may see, `ui/CollabPanel` the Collaboration tool window, `ui/CollabLanguage` a shared file's language features answered for guests by the host's server (a guest's copy is an `lsp/RemoteDocument` to the editor), `ui/CollabRelay` a session through an SSH host both people log in to (SSH port forwarding both ways). Depends on nothing in Editora. See the [plan](live-collaboration-plan-2026-12-02.md). |
| `toolchain/` | A project's JDK, Maven, Gradle, sbt and GraalVM: jkit's and SDKMAN's installs read from their folders (`JkitInstalls`, `SdkmanInstalls`); the project's pins as jkit reads them (`ProjectFiles`: `jkit status --json` when jkit is installed, else `.sdkmanrc` via `SdkmanRc`) and `.editora/settings.json` `toolchain` requests, matched to the installs (`ProjectToolchain`, `ToolRequest`); and every `jkit` command driven through its `--json` output (`JkitCli`: install, upgrade, use, remove, status, env, pin, unpin, sync, doctor, prune, config, self-update). `ui/ProjectScope` resolves it per window off the FX thread; `ui/ToolchainCommands` is the commands, `ui/JkitSettingsDialog` jkit's own settings. Also the runtimes this machine has, which running, debugging and Install all use: a JDK's tools (`JdkToolchain`) and Node.js (`NodeRuntimes`). Depends on nothing above `process`. |
| `download/` | Bounded HTTPS downloads: `Downloads` (the HTTPS check and the capped, deadline-bound body read) and `Unzip` (the guarded ZIP extract). Plugin installs, Install's tool downloads and the update check use it. A leaf. |

Dependency direction (arrows point at what a package depends on). The key invariants: `ui`
depends on everything and wires it together; `editor` and `completion` **never** depend on `ui`;
every subprocess goes through `process`.

Features *mostly* reach the editor through injected hooks, and every feature with behaviour,
state or I/O does (LSP, DAP, Git, search, AI, the linters' services, …). The known exceptions are
compile-time references from `editor` to:

- shared foundations — `base`, `config`, `i18n`, `editops`, `editorconfig`, `text`, `completion`, `snippet`,
  `markdown`, `structured`;
- pure, toolkit-free parsers and detectors that `EditorBuffer` calls for the gutter Run/Test markers
  and the per-format previews — `run`, `test`, `maven`, `http`, `macro`, `csv`, `logviewer`, `cron`,
  `systemd`, `sshconfig`, `fstab`, `dockerfile`, `ghactions`, `typst`, `mermaid`, `diagram`,
  `markwhen`.

`completion` references only `snippet`. Both lists are an explicit allowlist in
[`PackageDependencyTest`](../src/test/java/com/editora/PackageDependencyTest.java), which fails
when a new `com.editora.*` package is referenced from `editor` or `completion`, and whenever either
references `ui`. Treat the second group as debt to move behind providers, not as a pattern to
extend.

The rest of the package graph has one rule: no new dependency may close a cycle between top-level
packages. [`ArchitectureTest`](../src/test/java/com/editora/ArchitectureTest.java) reads the compiled
classes with [ArchUnit](https://www.archunit.org/) and checks every edge that lies on a cycle against
[`package-cycle-edges.txt`](../src/test/resources/com/editora/package-cycle-edges.txt), which records
today's tangle so that it can only shrink: 37 edges across 15 packages on 14 December 2026, in one
tangle around `config`, `run`, `editor`, `lsp` and `dap`. It started at 288 edges across 62
packages, most of them through the root package, where the start-up classes (`App`, `StartupPrep`) reach
16 packages while `Os` and `AppInfo` were used from 27. Those two now live in `base/`, which depends on
nothing above it, so nothing depends on the root package and `ui` is off every cycle. `ProgramArgs` moved
from `run` to `process`, which then depends only on `base` and `perf`. Then helpers moved down to the
package they belong to: `PathKeys` and `FileIdentity` to `io`, `PathDisplay` to `base`, `PidMarkStream` to
`process`, `MacroStore` to `macro`, `HistoryRevision` to `history`, folding to its own `fold/`, the
highlighting of an excerpt to `pdf`, and a sync URL's secrets to `config` (`UrlCredentials`). That ended
the `text` ↔ `markdown` tangle and `pdf` ↔ `print`, and took `io`, `todo`, `vfs`, `search`, `diff`,
`git`, `sync`, `history` and `macro` off every cycle. Last, `install` moved below `lsp` and `dap`: launching
a server reads where Install put it, so `lsp` and `dap` may depend on `install` but not the reverse. The
built-in servers' default commands went to `install/ServerDefaults`, `JvmServerCommand` and the java-debug jar
name (`JavaDebugJar`) to `install`, `PowerShellServerInstall` (PowerShell's language server, found where its
debugger is) to `dap`, the download helpers to `download/`, and `JdkToolchain` and `NodeRuntimes` to
`toolchain/`. When a change removes an edge, delete its line.

```mermaid
flowchart TD
    ui["ui<br/>(MainController, coordinators)"]
    editor["editor"]
    command["command"]
    config["config (+ migration)"]
    i18n["i18n"]
    features["feature packages<br/>lsp · dap · git · diff · search · todo ·<br/>snippet · template · pdf · mermaid · http ·<br/>web · macro · run · plugin · vfs · …"]
    process["process<br/>(ProcessRunner / ProcessRegistry)"]

    ui --> editor
    ui --> command
    ui --> config
    ui --> features
    ui --> i18n
    features --> process
    features --> config
    editor -. "feature hooks injected by ui<br/>(setXxxProvider) — no compile dep" .-> features
    editor -->|"pure parsers only<br/>(allowlisted)"| features
    editor --> config
    editor --> i18n
```

## Recurring patterns

You will see these everywhere; learn them once:

- **The off-thread service idiom** (`GitService`/`SearchService`/`MarkdownLintService`/…): a
  single daemon executor + a generation guard, posting results back via `Platform.runLater`.
  See [performance.md](performance.md).
- **The Canvas overlay idiom** (`SpellCheckOverlay`/`MarkdownLintOverlay`/…): a
  mouse-transparent `Canvas`, coalesced redraw, visible-paragraphs only, released to 1×1 when
  inactive. Recipe in [extending.md](extending.md#add-a-canvas-overlay).
- **The Project Map hybrid** (`ProjectMapView` + `ProjectMapModel`): native JavaFX controls own
  global/per-column filters, per-column hidden-file visibility, flow direction, breadcrumbs, focus, pin state,
  and history while a focusable Canvas measures labels, then draws and hit-tests the bounded visible
  hierarchy, content-sized movable column cards, directional connections, and overview. Expansion follows
  one focused Miller-style branch: opening a sibling prunes the old sibling branch so a depth column has one
  meaningful parent. Filesystem listing runs on one daemon executor behind a generation guard. The existing
  `ProjectPanel` tree remains the accessible fallback and shares its root, watcher refresh, Git state,
  modified/open predicates, search field, open-file callback, lazily built file-management context menu, and
  folder-first ordering contract with the map. See the
  [Project Map subsystem guide](subsystems/project-map.md) for its complete interaction, layout, and
  threading contracts.
- **The feature-coordinator pattern** (`LogViewerCoordinator`/`MermaidCoordinator`/…): pull a
  feature's logic out of `MainController` behind a `CoordinatorHost` interface so it is
  unit-testable. Recipe in [extending.md](extending.md#extract-a-feature-coordinator).
  `ExportCoordinator` owns source/preview PDF, HTML, Office and timeline exports, preview copying,
  CSV/spreadsheet and Project Map output, and print preparation. It owns the PDF, Office and print
  services and shuts them down when its window closes; Mermaid, Diagram and Typst renderers remain
  window-owned dependencies. Its command registration is called at the original position to preserve
  palette order. Preview menus and CSV/Map callbacks delegate to the same coordinator. Active buffers,
  settings and the owning window are resolved through `CoordinatorHost` at invocation time.
  The full ownership map is in [window coordinators](subsystems/window-coordinators.md), including
  the buffer completion boundary and lifecycle constraints.
- **Injected hooks** keep `editor`/`completion` free of `ui`. Don't add a `ui` import to
  `editor`; inject a `Supplier`/`Consumer`/small interface instead. `PackageDependencyTest`
  enforces it, and fails on any other new package dependency of those two packages.

## Where to start reading

- A feature end-to-end: pick one in its [window coordinator](subsystems/window-coordinators.md) (e.g. `PreviewCoordinator.applyMarkdownLint`), follow it
  into its package's pure core + its `EditorBuffer` hooks + its overlay/panel.
- The command system: `command/Command`, `CommandRegistry`, `KeymapManager`, `KeyDispatcher`.
- The build: [building-and-packaging.md](building-and-packaging.md).
