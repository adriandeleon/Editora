# Editora plugins

This guide is for people who write plugins: the folder layout, the manifest, the Java API, how Editora loads,
installs and trusts a plugin, packaging and the registry. How to install, update, remove and troubleshoot
plugins as a user is in the user guide on the website:
[Plugins](https://editora-project.dev/docs/plugins).

A plugin is a folder in the config directory containing a `plugin.json` manifest plus, optionally, a Java jar
and asset folders. Plugins run with full trust, like VS Code and IntelliJ extensions: there is no sandbox, and
a plugin can read and write the user's files and run programs. The feature is off by default, each plugin is
enabled on its own, and nothing loads until the next start.

Plugin support is **Alpha**: its Settings page carries an Alpha pill (`SettingsFrameBits.Stage.ALPHA`) and
the user guide says so. Alpha is about how complete the feature is, not a licence to break plugins: the
[API-level rule](#compiling-against-the-api-and-its-versions) below holds all the same.

## Where plugins live

```
<configDir>/plugins/<id>/        # the folder name is the plugin id
├── plugin.json                  # manifest (required)
├── <anything>.jar               # a Java plugin (optional)
├── lib/*.jar                    # extra jars on the plugin's classpath (optional)
├── snippets/<lang>.json         # declarative snippets (optional)
└── templates/<id>.json          # declarative file templates (optional)
```

`<configDir>` is `~/.editora` (or `~/.editora-dev` under `--dev`, or whatever `--config-dir` /
`EDITORA_CONFIG_DIR` points at). The enabled set is stored in `<configDir>/plugins.json`.

A plugin id is letters, digits, `-`, `_` and `.` (not starting with a dot, no `..`), and **must equal its
folder name**: a plugin *is* its folder. A folder whose `plugin.json` declares some other id is listed under
its folder name with a load error ("rename the folder to …") and nothing from it loads — otherwise a second
folder could run under the consent given to the plugin whose id it copied, and Remove on one row deleted the
other. `lsp`, `dap`, `typst` and `tools` are reserved: Editora keeps downloaded language servers, debug
adapters, the Typst CLI and single-binary tools (ShellCheck, shfmt) in `plugins/lsp`, `plugins/dap`,
`plugins/typst` and `plugins/tools`, so those folders are never treated as plugins (and Export Configuration
leaves them out). A folder whose `plugin.json` declares an invalid or reserved id is listed under its folder name with
a load error and nothing from it is loaded. *Remove* deletes the plugin's own folder — always a direct child
of `plugins/` — never a path built from the manifest id.

Plugins are discovered and their classes loaded **once at startup**, and that **launch set** is what every
window of the session runs — the first window and any opened later. Enabling, disabling, installing,
updating or removing a plugin takes effect **on the next launch** — there is no hot reload. (New windows used
to read the live list, so a declined update, a plugin just switched off, or two versions of one plugin could
run before a restart.) Settings → Plugins compares each row with the launch set and says what a restart will
change, with a *Restart now* next to it.

## The manifest (`plugin.json`)

```json
{
  "id": "example",
  "name": "Example Plugin",
  "version": "1.0.0",
  "main": "com.example.editora.HelloPlugin",
  "apiVersion": 1,
  "keymap": {
    "C-M-S-e": "insertStamp"
  },
  "commands": [
    {
      "id": "date",
      "title": "Example: Print Date (external command)",
      "run": ["bash", "-lc", "date"]
    }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `id` | The plugin id: its folder's name (it may be omitted). Command ids are namespaced `plugin.<id>.<cmd>`. |
| `name` / `version` | Shown on the Settings → Plugins page. |
| `main` | Fully-qualified class implementing `com.editora.plugin.Plugin`. Omit for a **declarative-only** plugin. |
| `apiVersion` | The plugin API level it was built for (`PluginApi.VERSION`; 1 when omitted). An Editora with an older API lists the plugin with "needs plugin API N" and loads nothing of it. |
| `keymap` | Chord → command id. A bare id (`"insertStamp"`) is this plugin's own command (`plugin.<id>.insertStamp`); a dotted id is used as written (a built-in, e.g. `file.save`); `""` removes the chord. |
| `keymaps` | Optional chords for one keymap only: `{"emacs": {"C-c C-x s": "insertStamp"}, "cua": {...}}`. While that keymap (`emacs`, `cua`, `vscode`, `intellij`, `sublime`) is active its entry is used **instead of** `keymap`; other keymaps get `keymap`. Chords mean different things per keymap (`C-c` copies in CUA but starts a prefix in Emacs), so one flat map rarely suits them all. |
| `commands` | Palette commands that run an external program (`run` is an argv list; `dir` is an optional working dir relative to the plugin). What the program prints is shown in the status bar and the Message Log. |
| `languages` | Languages the plugin brings, each entry as in the config folder's `languages.json` (`id`, `name`, `grammar` relative to the plugin folder, `extensions`, `fileNames`, `lineComment`, `blockComment`, `indentation`). Read by `PluginLanguages`; see below. |
| `languageServers` | Language servers the plugin brings, each entry as in `language-servers.json` (`id`, `name`, `command`, `languages`, `rootMarkers`, `initializationOptions`, `settings`, `enabled`). A `command` whose program is a relative path (`bin/ls`) runs the plugin's own copy. |

Unknown fields are ignored (the parser is lenient), so a manifest can carry extra metadata.

## Declarative contributions (no code)

- **Snippets** — drop `snippets/<lang>.json` (VS Code / TextMate snippet format). They merge into the
  built-in snippets for that language, in the order **bundled < plugin < user**: a plugin entry with the
  name of a bundled snippet replaces it, and a plugin trigger shadows a bundled snippet's — but the
  user's own `<configDir>/snippets/<lang>.json` wins over both, by name and by trigger, and can switch a
  plugin's snippet off with `"<name>": { "disabled": true }`. An optional `"scope"` (comma-separated
  language ids) limits an entry, which is how a `snippets/global.json` entry targets a few languages.
- **Templates** — drop `templates/<id>.json` (the same format as Editora's bundled file templates; see
  [templates](subsystems/templates.md)). A plugin template overrides a bundled one with the same id; the
  user's own `~/.editora/templates/<id>.json` overrides both. Plugin templates are listed in Settings →
  Templates tagged "plugin".
- **Keybindings** — the manifest `keymap` (and `keymaps`) map. A chord that takes one another command had is
  named in the Message Log when the plugin loads, and the consent dialog says what it replaces. Your own
  key bindings always win over a plugin's.
- **External commands** — the manifest `commands` array; each becomes a palette entry
  `Example: …` that runs its argv via Editora's subprocess runner (with a timeout).
- **Languages and language servers** — the manifest `languages` and `languageServers` arrays, in the schemas of
  `languages.json` and `language-servers.json` and read by the same parsers (`UserLanguages.parseEntries`,
  `CustomServers.parseEntries`). `PluginLanguages` refuses a path that leaves the plugin folder (absolute, `..`,
  or a symbolic link out), a built-in language id, a bundled grammar scope, an extension or file name Editora gives
  another language, and a language one of Editora's servers serves; `PluginLanguages.merge` puts them beside the
  user's own (`UserLanguageFiles`), the user's winning, and of two plugins the first by id. Unlike everything
  else here they are not frozen into the launch set: `PluginManager.languageSources()` is read again (off the FX
  thread) after every enable, disable, install, removal and Reload (`WindowManager.pluginLanguagesMayHaveChanged`),
  so they follow at once. Problems go on the plugin's Settings row, its Doctor row and the Message Log. They are
  in the consent dialog and its fingerprint (each server's command and languages, each language's id, grammar
  and names), only when the plugin declares some, so a plugin without them keeps its fingerprint. They are
  manifest fields, not plugin API: `PluginApi.VERSION` stays (the level counts members of the API types, see
  `PluginApiCompatibilityTest`), and an older Editora ignores the fields and loads the rest of the plugin.

## Java plugins (the SPI)

Implement `com.editora.plugin.Plugin`:

```java
package com.example.editora;

import com.editora.plugin.*;

public class HelloPlugin implements Plugin {
    @Override public void start(PluginContext ctx) {
        ctx.registerCommand("sayHello", "Example: Say Hello",
                () -> ctx.setStatus("Hello!"));
        ctx.bindKey("C-M-S-y", "sayHello");
        // … tool windows, editor menu items, status segments …
    }
    @Override public void stop() { /* window closed */ }
}
```

`PluginContext` is the capability surface (one instance **per window** — Editora is multi-window, so
`start` runs once per open window; tool-window content nodes are built fresh each time).

**Threads.** `start` and `stop` run on the JavaFX application thread, during window construction and
window close: they must return quickly — do I/O, network calls and long setup on your own (daemon) thread.
Editora times every `start`; one that takes 250 ms or more is named in the Message Log and on its Settings
row, because it holds up every window as it opens. Call the context and `ActiveEditor` from the FX thread
too: from another thread a write (`setText`, `insertAtCaret`, `registerCommand`, `setStatus`, …) is handed to
the FX thread, and a read (`text()`, `selectedText()`, `caretLine()`, `filePath()`, `activeEditor()`) throws
`IllegalStateException` instead of racing the editor. Editora exits when its last window closes even if a
plugin thread is still running.

**Failures.** A plugin whose `main` class is missing or not a `Plugin`, or whose `start` throws, is reported
in the Message Log and on its Settings row, and shows in Doctor → Plugins. What a failing `start` had added
(commands, chords, tool windows, menu items, status segments) is taken back, and its `stop` is called so it
can release what it opened, and its context is closed: a worker it started that calls the context later
changes nothing. Its chords stay off when the keymap is rebuilt, and Doctor does not count it as running. A
command, menu item or status segment that throws is reported with the plugin's name.

**Class loader.** `start`, `stop`, commands, menu items and status segments run with the plugin's own class
loader as the thread's context class loader, so `ServiceLoader`, JDBC drivers and Jackson modules find the
plugin's `lib/` jars and `META-INF/services`.

| Method | Adds |
| --- | --- |
| `registerCommand(id, title, action)` | A palette command. The id is **always** namespaced to the plugin (`gpg.encrypt` becomes `plugin.<id>.gpg.encrypt`), so a plugin cannot replace a built-in or another plugin's command. A blank title shows as "<plugin name>: <id>". |
| `bindKey(chord, commandId)` | A keybinding: a bare id is the plugin's own command, a dotted one a built-in. Kept across keymap switches and keybinding edits. |
| `registerToolWindow(id, title, side, content, commandId)` | A dockable tool window (`LEFT`/`RIGHT`/`BOTTOM`), using the default plugin (jigsaw) stripe icon. Its stripe is gated on an open editor buffer (hidden on a non-buffer tab like Welcome). |
| `registerToolWindow(id, title, side, content, commandId, icon)` | Same, with a custom stripe icon: `icon` is a `Supplier<javafx.scene.Node>` (e.g. an `SVGPath` with the `toolbar-icon` style class, themed for light/dark). Called per window/repaint, so it must return a fresh node each time; `null` (or a null result) falls back to the jigsaw. Also buffer-gated. |
| `registerToolWindow(id, title, side, content, commandId, icon, needsBuffer)` | Full form. The tool window registers its own toggle command; a `null` or blank `commandId` uses `id`. Don't register a command of your own under that id: the toggle replaces it. `needsBuffer = true` (the default of the other overloads) gates the stripe on an open editor buffer — for a tool window that acts on the active editor. Pass `false` for a self-contained tool window (scratchpad, calculator, color picker, …) that should stay available regardless of the active tab. |
| `addEditorMenuItem(label, action)` | An editor right-click item; the action gets an `ActiveEditor`. |
| `addStatusBarSegment(label, commandId)` | A clickable (and keyboard-reachable) status-bar segment; its tooltip names the plugin. A `null` `commandId` makes a label that runs nothing. |
| `activeEditor()` | A facade over the buffer that is active **when it is called** (`filePath`/`text`/`selectedText`/`caretLine`/`replaceSelection`/`insertAtCaret`/`setText`/`openPath`). It stays on that buffer: a formatter that finishes on a worker writes into the file it started on, never into whatever tab is in front by then; once that tab is closed it reads as empty and ignores writes. Ask for it again for the current tab. `setText` replaces the whole buffer (undoable) — for whole-file transforms like formatting. On the FX thread, for a file up to about half a million characters, it is applied before it returns; for a bigger or narrowed file it is worked out on another thread and applied a moment later, and if the user types in between, their edit wins, the replacement is dropped and the user is told. `caretLine` counts from the top of the file in a narrowed buffer too. `filePath` can be on a remote (SSH) file system: compare `path.getFileSystem()` with `FileSystems.getDefault()` before `toFile()` or running a process there. |
| `pluginDir()` / `dataDir()` / `configDir()` | Paths (a writable per-plugin `data/`, made at launch, so it exists when `start` runs). `data/` survives an update of the plugin: the rest of the folder is replaced, `data/` is carried over, and a file the user already has wins over one of the same name shipped in the archive. Removing the plugin deletes it. |
| `log(msg)` / `setStatus(msg)` | Debug log / status echo. |
| `openUrl(url)` | Opens a web address in the browser (through the same checks as a link in a document). |
| `registerDecorator(id, decorator)` | **Plugin API level 2.** Decorates files from the plugin's code: text colours, washes behind ranges, problems, inline notes and gutter marks. See [Decorators](#decorators-plugin-api-level-2). The id is namespaced like a command's; the returned handle asks for a fresh pass (`refresh()`, `refresh(path)`) or removes the decorator (`remove()`), from any thread. |

### Decorators (plugin API level 2)

A `Decorator` is asked about files; it never tracks them. Editora calls `decorate(DocumentSnapshot)` **off the
FX thread** when a file is shown, a pause (400 ms) after each edit, and on `refresh()`; a tab in the background
is asked when it comes to the front. `appliesTo(DocumentInfo)` runs first, on the FX thread, and should only look
at `languageId()` or the file name. Untitled buffers, files in large-file mode and narrowed buffers are not asked.

The answer is a `Decorations` value: plain records with positions (0-based line, column in UTF-16 units) and
**theme roles**, never colours or nodes, so they look right in every theme:

| Record | Drawn as | Notes |
| --- | --- | --- |
| `TokenStyle(range, role, bold, italic)` | The text coloured as `KEYWORD`, `STRING`, `TYPE`… | Over the grammar's colours, under a language server's semantic ones. Only in files Editora highlights with a grammar. |
| `Highlight(range, tint)` | A wash behind the range | `ACCENT`, `INFO`, `SUCCESS`, `WARNING`, `ERROR` or `MUTED`. |
| `Problem(range, severity, message, code, url)` | A squiggle, a scrollbar mark, a row in **Problems** (source: the plugin's name), and the hover | Also where no language server runs. |
| `InlineNote(line, col, text, tint, tooltip, key)` | Text inline that is not part of the file | `col` = `END_OF_LINE` puts it after the line. |
| `GutterMark(line, icon, tint, tooltip, key)` | A shape in its own gutter column | `DOT`, `BAR`, `ARROW`, `CHECK`, `CROSS`, `FLAG`, `STAR`, `DIAMOND`; one per line, the first decorator's. |

A note or mark with a `key` is clickable: `clicked(doc, key, line)` runs on the FX thread with the line as the
text is now.

- **Stale answers are dropped.** A pass answers for one text version; if the user typed meanwhile, the answer is
  thrown away and a newer pass answers. Until then what was drawn follows the text: whatever lies on the lines an
  edit touched is hidden, the rest moves with its lines. A pass for the same file cancels the one before it
  (`DocumentSnapshot.cancelled()` turns true; check it in a long loop).
- **Caps.** At most 50,000 tokens, 10,000 highlights, 5,000 problems, 2,000 notes and 5,000 gutter marks per
  decorator and file (`Decorations.MAX_*`); the rest are left out and the Message Log says so once.
- **Failures.** A `decorate` or `appliesTo` that throws is named in the status line once per window and logged.
  After three failures in a row on a file the decorator rests there until the file is edited. A pass slower than
  2 s is named in the Message Log once.
- **The user's switch.** Settings → Plugins shows **Show decorations** under a plugin that registered a
  decorator; turning it off takes its decorations away in every window without disabling the plugin.
- **Threads.** Two passes run at a time across all windows, on a pool of their own, with the plugin's class
  loader as the context loader.

See `examples/example-plugin`, whose decorator marks every TODO and FIXME.

**The supported API is `Plugin`, `PluginContext`, `ActiveEditor` and `ToolWindowSide`, and from level 2 `Decorator`,
`DecoratorHandle`, `DocumentInfo`, `DocumentSnapshot` and `Decorations`.** Other public types
in `com.editora.plugin` (`PluginManager`, `PluginInstaller`, `PluginRegistry`, …) and in the other exported
packages (`command`, `ui`, `editor`, `config`) can be reached, because the module exports them, but they are
Editora's internals: they change without notice, and reaching around the facade (for example to a tab's
`EditorBuffer`) skips its read-only, undo and encryption guards. Splitting the API into a package of its own
is on the TODO list.

**Dependencies.** Bundle what your plugin uses inside its jar (or `lib/`). A plugin's loader looks in the
plugin's own jars first and in Editora's after (`PluginClassLoader`), so a plugin that bundles its own Jackson,
Gson or commons library runs with that copy, whatever version Editora ships: Editora updating a library does
not break it. The JDK, JavaFX and `com.editora.*` (which holds the API) always come from Editora, so the types
the two sides pass each other are the same classes. A library the plugin does not bundle comes from Editora's
copy, which can change in any release: bundle it to be safe. The JDK modules are the ones the packaged app links, not the
whole JDK: check `bin/java --list-modules` in an installed Editora before relying on one (`java.compiler`,
`jdk.zipfs` and `javafx.web`, for example, may not be there). One bad plugin never blocks the others: a
failure is isolated, logged, and shown on the Settings page.

Generate the Javadoc for the plugin API with `./mvnw -Papidocs javadoc:javadoc` (output under
`target/reports/apidocs`). That run also doclint-validates the API's references/HTML, so a broken `@link`
in the public surface fails the build.

### Compiling against the API, and its versions

The API is ten types in `com.editora.plugin`: `Plugin`, `PluginContext`, `ActiveEditor`, `ToolWindowSide`,
`PluginApi`, and from level 2 `Decorator`, `DecoratorHandle`, `DocumentInfo`, `DocumentSnapshot` and
`Decorations` (with the records and enums nested in it). They name nothing of Editora beyond each other (`PluginApiJarTest`), so each release attaches them on
their own as **`Editora-<version>-plugin-api.jar`**: compile against it and JavaFX's `javafx-base`,
`javafx-graphics` and `javafx-controls` (`provided` scope in Maven: Editora supplies both at run time), not against
Editora's whole build. `./mvnw package` builds the same jar as `target/editora-<version>-plugin-api.jar`.

`PluginApi.VERSION` is the API's level, and a plugin names the one it needs as `apiVersion` in `plugin.json`. The
level goes up by one when the API gains something; nothing in these types is removed or changed incompatibly
without staying, deprecated, for at least one minor release first.

**A plugin survives Editora's releases while its API level is there.** Nothing about a plugin depends on
Editora's own version: it loads, its consent stays, and Browse offers it on any release whose `PluginApi.VERSION`
is the plugin's `apiVersion` or higher. Three tests hold Editora to that:

- `PluginApiCompatibilityTest` (guard) compares the API, member by member, with
  `src/test/resources/com/editora/plugin/plugin-api.txt`. A member removed or changed fails it. A member added
  fails it until `PluginApi.VERSION` goes up and the member is listed at the new level. `Plugin` and `Decorator`,
  which plugins implement, may only gain `default` methods.
- `PublishedPluginsLinkTest` loads every plugin the registry published, as released (the archives under
  `src/test/resources/com/editora/plugin/published/`), and checks that each method, field and class its code
  refers to outside its own jars (the API, JavaFX, the JDK) still resolves.
- `PluginRealJarTest` checks that a plugin runs with the library copies it bundles. Other exported packages (`com.editora.ui`,
`.editor`, `.config`, `.command`) are reachable from a plugin, as the class loader below allows, but they are not
the API: they change without notice.

The jar is not on Maven Central yet; it is a release asset.

### How loading works (and why it's jlink-safe)

The packaged installers are a **sealed jlink image with no module path at runtime**. Plugins are therefore
loaded by a child `PluginClassLoader(jarUrls, appClassLoader)` (a `URLClassLoader`) whose parent is the app
module's loader: the JDK, JavaFX and Editora's types come from there, anything else from the plugin's jars first
(see Dependencies above). There is **no `ServiceLoader`, no `ModuleLayer`** — compile your plugin on a plain **classpath**
(not the module path). This is identical in `mvn javafx:run` and in the installed `.app`/`.msi`/`.deb`.

### Retired plugins

A registry plugin whose feature moved into Editora is *retired* (`plugin/RetiredPlugins`): an installed copy is
removed at startup — after what it remembered that the built-in feature can use is carried over — and the id is
never discovered, installed or listed again, so the two never run side by side. Today: `gpg-tools`, replaced by
built-in encrypted files ([ADR 0017](decisions/0017-encrypted-files.md)).

## Building a plugin

See [`examples/example-plugin/`](../examples/example-plugin/) — a complete reference plugin exercising
every extension point, with a `build.sh` that compiles against the plugin API jar + JavaFX, packages the jar,
and produces a distributable `example.zip` (+ its SHA-256). For more, real single-purpose plugins (text
transforms, hashing, a scratchpad tool window, an external-formatter runner, a live regex tester, …) — each
with complete source — see the catalog in the registry repo
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins) under `plugins/<id>/`.

## How installs work

There are three ways in, all behind *Settings → Plugins* and its *Enable plugins* switch; the user guide
describes them for users. For the code:

- **Registry** (`plugins.browse`): fetches the registry's `index.json` over HTTPS, downloads the chosen
  entry's `.zip`, **verifies its SHA-256**, checks that the archive is the plugin and version the entry names,
  and stages it. Entries that need a newer Editora are greyed, deprecated ones marked. The registry URL is a
  setting with a baked-in default; only `https://` addresses are taken.
- **From a file** (`plugins.installFromDisk`): stages a local `.zip`, with no checksum to match.
- **By hand**: a folder copied into `<configDir>/plugins/<id>/` is found by *Reload Plugins* and goes through
  the same consent when it is ticked.

**Staged installs.** An archive is unpacked into a staging folder beside the plugins
(`plugins/.installing-*`) and nothing in `plugins/` changes until the user has seen what it does and chosen
*Enable*. *Cancel* leaves the plugins folder as it was: a declined update keeps the version installed before —
enabled, if it was. The question says what kind of install it is: *Install*, *Update X 1.0 → 1.1*,
*Reinstall*, a *downgrade*, or *Replace A with B* when a different plugin declares an installed plugin's id
(it would take that plugin's place and its saved `data/`). A plugin that runs in this session is not replaced
under itself — its jar is open, and Windows cannot move or delete an open jar: the new version waits as
`plugins/.pending-<id>` and is swapped in at the next start, before anything loads. An install over a
plugin folder that is a symbolic link (a plugin under development) is refused. Status and errors appear on
the Plugins page under the buttons as well as in the status bar, in the user's language, in a dialog titled
"Plugins".

**Removing.** *Remove* on a row deletes that row's folder after naming the plugin and the data it saved.
A plugin running in this session is switched off at once and deleted at the next start (a
`plugins/.remove-<id>` marker). `plugin.json` is deleted last, so a folder that cannot be fully deleted is
still listed and can be removed again.

Every install unpacks with a **zip-slip guard** + size caps; the registry index and remote downloads are
read with a hard size cap (a hostile registry can't exhaust memory), HTTPS-only, with no `https→http`
downgrade. Remote installs require a matching SHA-256.

**Consent at enable.** Because enabling a plugin arms its code on the next launch, Editora shows a
**capability-disclosure confirm** before any plugin is enabled (after a Browse/file install, and when a
plugin's checkbox is ticked): its **main class and every jar** its loader reads, each **external command** with
its title, its exact argv (quoted, part by part, never cut) and where it runs, each **chord** in the active
keymap's notation with the command it replaces (or removes), the group of multi-key shortcuts it hides
(`C-c C-h` over `C-c C-h p`) or the shorter chord that keeps it from ever firing (`C-c C-e` behind `C-c` =
Copy), the flat `keymap` that applies to every keymap without an entry of its own, and the snippets and
templates it adds. Manifest strings are escaped (line breaks, tabs, control and bidi characters are shown,
not obeyed), and names and titles are capped, the list scrolls
inside a fixed-height box, and *Cancel* is the default button. A plugin whose `plugin.json` could not be read
cannot be ticked at all — there is nothing to disclose. The registry URL is configurable, and a
**non-default registry** is flagged with its host in Settings and in the install question.

**Consent is bound to what was shown.** `plugins.json` stores, with each enabled plugin, a fingerprint of
that disclosure (main class, jar names, commands, keymaps — not the name, the version or the jars' bytes). A
plugin whose capabilities differ from what the user agreed to — an update that adds code or a command, or a
different plugin put into the folder of one removed by hand — does not load (a jar replaced in place, under the
same name, is not caught: that takes write access to the config folder, which could edit `plugins.json` as
well); its row says "Changed since you enabled it", and
ticking it shows the new disclosure. Entries of plugins whose folder is gone are dropped at launch, so a
stale consent cannot arm whatever appears under that name later. (Plugins enabled before fingerprints
existed adopt the one of what is installed at the first launch after the upgrade.)

MCP clients (agents) cannot run `view.togglePlugins`, any `plugins.*` command or a trust command: those are
security decisions for the user alone.

This is consent, not a sandbox — see Limitations.

## Publishing (registry)

A registry is a single **`index.json`** you host over HTTPS (a `raw.githubusercontent.com` file or GitHub
Pages). Each entry points at a plugin **`.zip`** whose top level is the plugin folder contents
(`plugin.json` + jar + `snippets/`…) — unzipping it yields exactly what lives under `plugins/<id>/`.

```json
{
  "schemaVersion": 1,
  "plugins": [
    {
      "id": "example",
      "name": "Example Plugin",
      "version": "1.0.0",
      "description": "…",
      "author": "you",
      "homepage": "https://github.com/you/editora-plugins",
      "download": "https://github.com/you/editora-plugins/releases/download/example-v1.0.0/example.zip",
      "sha256": "<lowercase-hex sha-256 of example.zip>",
      "apiVersion": 1
    }
  ]
}
```

To publish a plugin:

1. Build its `.zip` (e.g. `examples/example-plugin/build.sh` prints the archive **and its SHA-256**).
2. Attach the `.zip` to a **GitHub Release** in your plugin/registry repo.
3. Add an entry to `index.json` with the release-asset `download` URL and the `sha256` from step 1
   (the zip stores timestamps, so its hash changes per rebuild — use the value for the asset you upload).

The live registry — a complete, working `index.json` (signed) plus every plugin's source — is
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins) (Editora's baked-in
default); use it as the template for your own.
`download` + the registry URL must be **HTTPS**; an entry whose `apiVersion` (the plugin API level it needs, 1
when omitted) is above this Editora's `PluginApi.VERSION` is shown greyed, "Needs plugin API N", and not
installable. Editora's own version is not compared: `minEditoraVersion` is read only by Editoras from before
`apiVersion` and may stay in the index for them (set it to the oldest release that has the API the plugin needs,
never above the latest release, or those Editoras cannot install it). An optional `"deprecated": "<reason>"` marks an entry Browse should warn about (its
feature is built in now, it is unmaintained); it can still be installed. An index whose `schemaVersion` is
newer than this Editora reads is refused. Each entry's `id` and `version` must match the `plugin.json` inside
its archive.

### Signing the registry (authenticity)

The SHA-256 in each entry gives *integrity* (the download matches the index) but not *authenticity* — a
compromised registry could change both. Editora therefore verifies a **detached Ed25519 signature of the
whole `index.json`** against a **bundled public key**, and **"Require a signed registry"** (Settings → Plugins,
default **on**) blocks installs from a registry that doesn't verify. It is about the registry: a `.zip` you
install from a file yourself is not checked. A signed index + the per-entry SHA-256
then chain authenticity to every plugin.

Workflow (one keypair, JDK-only — no dependencies; see `scripts/PluginSigningTool.java`):

```sh
# once: generate the registry keypair (keep the private key secret — never commit it)
java scripts/PluginSigningTool.java keygen editora-registry.pub editora-registry.key
#   → bundle editora-registry.pub at resources/com/editora/plugin/editora-registry.pub

# after every edit to index.json: re-sign and publish index.json.sig next to it
java scripts/PluginSigningTool.java sign editora-registry.key index.json   # writes index.json.sig
```

Editora fetches `<registry-url>.sig` alongside the index and verifies it. If you run your **own** registry
(it can't be signed with Editora's bundled key), either turn off "Require a signed registry" or ship a build
with your own bundled public key. Signing proves *who* published — it is **not** a sandbox.

## Limitations

No sandbox, no hot reload, no inter-plugin dependencies, no per-plugin signatures (the registry index is
signed; each download is checked by SHA-256), no index expiry (an older signed index still verifies), no
app-level plugin lifecycle or buffer events, no `${file}` variables in declarative commands, no per-plugin
settings page, and no decorations from code outside the text editor (the Project Map, tool windows). These are deferred; the manifest/registry generalizes
to them.

## Trying a plugin while you write it

- Use a separate configuration (`--dev`, which uses `~/.editora-dev`, or `--config-dir <dir>`), so a plugin
  under development is installed and enabled there rather than in the configuration you work in.
- Put the plugin folder, or a symbolic link to your build output, at `<configDir>/plugins/<id>/`, click
  *Reload Plugins*, tick it and restart. An install from a registry or a file over a folder that is a symbolic
  link is refused, so a linked plugin under development is never overwritten.
- When it does nothing, its row in *Settings → Plugins* says why (a load error, "failed to start", "main class
  not found", "changed since you enabled it", or a pending restart), and so does Doctor → Plugins. Changing the
  main class, the jars, a command or a chord changes the disclosure fingerprint, so the plugin has to be ticked
  again before it loads.
- A chord that does nothing may be shadowed by a binding of your own (yours win), or given only for another
  keymap (`keymaps` above).
- Starting Editora with **`--disable-plugins`** loads no plugin at all for that session (nothing is saved) —
  the way out of a plugin that hangs or breaks startup. The Settings page and Doctor say when it is on.

What users see when a plugin fails, and what to do about it, is in the user guide's
[troubleshooting](https://editora-project.dev/docs/plugins#troubleshooting).
