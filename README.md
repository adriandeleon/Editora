![Editora logo](src/main/resources/com/editora/icons/icon-128.png)

# Editora

[![CI](https://github.com/adriandeleon/Editora/actions/workflows/ci.yml/badge.svg)](https://github.com/adriandeleon/Editora/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/adriandeleon/Editora)](https://github.com/adriandeleon/Editora/releases/latest)
[![License: MIT](https://img.shields.io/github/license/adriandeleon/Editora)](LICENSE)
![Java](https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-27-1e90ff)
![Platforms](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-lightgrey)
[![Pauta](https://img.shields.io/badge/Pauta-6.2.0%20%C2%B7%20Partial-d29922)](https://editora-project.dev/docs/pauta/)
[![Stars](https://img.shields.io/github/stars/adriandeleon/Editora?style=flat)](https://github.com/adriandeleon/Editora/stargazers)

A keyboard-driven, cross-platform programmer's text editor built with **JDK 25**, **JavaFX 27**,
[**RichTextFX**](https://github.com/FXMisc/RichTextFX) and **Maven**. Every action is a registered
command, reachable from an Emacs-style keymap or a fuzzy command palette.

🌐 **[editora-project.dev](https://editora-project.dev)** — [features](https://editora-project.dev/#features),
[user docs](https://editora-project.dev/docs/), [screenshots](https://editora-project.dev/screenshots/),
[every command](https://editora-project.dev/commands/), [keybindings](https://editora-project.dev/keybindings/),
[plugins](https://editora-project.dev/plugins/), [what's new](https://editora-project.dev/whats-new/)
and the [news](https://editora-project.dev/news/).
The site's source is [adriandeleon/editora-website](https://github.com/adriandeleon/editora-website).

<a href="https://editora-project.dev/screenshots/"><picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://editora-project.dev/screenshots/hero/editor.dark.jpg">
  <img alt="Editora editing a Java file" src="https://editora-project.dev/screenshots/hero/editor.jpg">
</picture></a>

Working toward [Pauta (the adl desktop apps guidelines)](https://pauta-project.dev/), edition [6.2.0](https://pauta-project.dev/6.2.0/), [Pauta conformance: Partial](https://editora-project.dev/docs/pauta/).

Editora is written with Claude Code, under guardrails the build enforces: see [How it's built](#how-its-built).

## Highlights

Each link opens the feature's page on the website; the [user docs](https://editora-project.dev/docs/)
have the full reference.

- **Every action is a command.** Bind it to a key or run it from the fuzzy palette; menus, toolbar
  and keymaps all dispatch through the same registry.
  ([command-driven core](https://editora-project.dev/features/command-driven-core))
- **Five keymaps.** Emacs by default, with chord sequences, the kill ring, rectangles, narrowing and
  a prefix argument; CUA, Sublime Text, VS Code and IntelliJ IDEA too. Switch live, rebind anything.
  ([keymaps](https://editora-project.dev/features/keymaps),
  [Emacs heritage](https://editora-project.dev/features/emacs-heritage))
- **Navigation that keeps your place.** Search Everywhere over commands, files and symbols; a
  server-free symbol index for 16 languages; back/forward, recent locations, peek definition, sticky
  scroll and preview tabs.
  ([Search Everywhere](https://editora-project.dev/features/search-everywhere),
  [code navigation](https://editora-project.dev/features/code-navigation))
- **Code intelligence.** 29 language servers, auto-detected on `PATH` or installed from Settings:
  diagnostics, go-to, rename, code actions, Java refactorings and code generation, inlay hints and code
  lenses. Step-debug 20 languages over DAP, among them Java, Kotlin, Python, JavaScript and TypeScript, Go,
  Rust, C/C++, C# and Ruby; run files, project main classes (JavaFX apps included) and the test at the
  caret, with saved configurations.
  ([LSP](https://editora-project.dev/features/lsp),
  [debugging](https://editora-project.dev/features/debugging),
  [run configurations](https://editora-project.dev/features/run-configurations))
- **Git and GitHub through your own CLIs.** Gutter change bars with hunk stage and revert, a Commit
  window, a Git Log with graph and history search, blame, stashes, patches, branches, remotes and
  worktrees; pull requests, reviews and CI runs through `gh`.
  ([Git](https://editora-project.dev/features/git),
  [GitHub](https://editora-project.dev/features/github))
- **Diff and merge.** Side-by-side or unified with word-level highlights, directory compare, a
  three-way resolver for conflicts, and a standalone `--diff-ui` mode.
  ([diff & merge](https://editora-project.dev/features/diff-merge))
- **Previews for what you write.** Markdown with GitHub styling, math, lint and PDF/HTML export;
  Mermaid, Graphviz, PlantUML and Typst; JSON/YAML/TOML/XML trees and OpenAPI docs; SVG, CSV, PDF and
  images; plain-English readings of crontab, fstab, systemd, SSH config, Dockerfile and GitHub
  Actions files.
  ([previews](https://editora-project.dev/features/previews),
  [Markdown](https://editora-project.dev/features/markdown-preview),
  [diagrams](https://editora-project.dev/features/diagrams),
  [Typst](https://editora-project.dev/features/typst))
- **Editing aids.** TextMate highlighting for 40+ languages, snippets for 30, file templates,
  EditorConfig, spell checking, multiple cursors, editor groups, auto-close and auto-rename tags,
  keyboard macros, abbreviations, Local History and crash recovery.
  ([syntax highlighting](https://editora-project.dev/features/syntax-highlighting),
  [snippets](https://editora-project.dev/features/snippets),
  [multiple cursors](https://editora-project.dev/features/multiple-cursors),
  [macros](https://editora-project.dev/features/macros),
  [Local History](https://editora-project.dev/features/local-file-history))
- **Tooling in the window.** Task windows for Maven, Gradle, npm, Cargo and Go; an HTTP client for
  `.http` files; a server log viewer with follow and filters; HTML live preview; remote files over
  SFTP; and a Doctor screen that checks every external tool.
  ([build tools](https://editora-project.dev/features/build-tools),
  [HTTP client](https://editora-project.dev/features/http-client),
  [log viewer](https://editora-project.dev/features/log-viewer),
  [remote files](https://editora-project.dev/features/remote-sftp),
  [Doctor](https://editora-project.dev/features/doctor))
- **Extensible.** Plugins from a signed registry, an AI agent over the Agent Client Protocol plus
  one-shot AI actions, and an embedded MCP server so an agent can drive the editor.
  ([plugins](https://editora-project.dev/features/plugins),
  [AI](https://editora-project.dev/features/ai),
  [MCP](https://editora-project.dev/features/mcp))
- **Yours to shape.** 30 themes, five bundled coding fonts, Zen, Expert and Simple UI modes,
  settings sync through a Git repository you own, and an interface in eleven languages.
  ([themes & fonts](https://editora-project.dev/features/themes-fonts),
  [Zen mode](https://editora-project.dev/features/zen-mode),
  [settings sync](https://editora-project.dev/features/settings-sync),
  [localized UI](https://editora-project.dev/features/localized-ui))

## Install

Download the package for your platform from [GitHub Releases](https://github.com/adriandeleon/Editora/releases/latest),
or use the OS-detected button on the [home page](https://editora-project.dev/#download).

- **macOS** — `.dmg` for Apple Silicon (`macos-arm64`) or Intel (`macos-x64`), or on Apple Silicon
  `brew install --cask adriandeleon/tap/editora`.
- **Windows** — `.msi` (x64).
- **Linux** — `.deb`, `.rpm` or `.AppImage` (x64), or a portable `.tar.gz` with an `install.sh`
  (x64 and arm64). The `.deb` and the tarball add an `editora` command and a menu entry. On Debian
  and Ubuntu, the [Vitrina](https://vitrina-project.dev) apt repository installs the same `.deb` and
  keeps it updated with `apt upgrade`.
- **Any OS with a JDK 25** — a per-platform fat jar, run with `java -jar`.

The [Getting Started](https://editora-project.dev/docs/getting-started/) guide has the steps for every
package, adding the apt repository, checking that the install runs, updating and removing.

The native packages bundle their own Java runtime. The macOS DMGs are signed and notarized by Apple.
`checksums_sha256.txt` on each release lists the SHA-256 of every file
(`sha256sum --ignore-missing -c checksums_sha256.txt`). Every Linux download has an OpenPGP signature
beside it (`<file>.asc`), by the key attached to the release as `editora-signing-key.asc`:

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-0.32.0-linux-x64.deb.asc Editora-0.32.0-linux-x64.deb
```

The `.rpm` is signed inside too, for `rpm -K` and dnf. The Windows installer is still **unsigned**,
so Windows SmartScreen stops the first launch until you allow it; the Getting Started and
Troubleshooting pages in the [user docs](https://editora-project.dev/docs/) walk through it.

Every release file has a signed build provenance attestation, so you can check that a download was built
by this repository's release workflow from the tagged commit:

```bash
gh attestation verify Editora-0.32.0-linux-x64.deb --repo adriandeleon/Editora --source-ref refs/tags/v0.32.0
```

On the first launch the Welcome page asks whether to check for new versions, and nothing is sent until you
answer. Said yes, a few seconds after it starts Editora asks GitHub's API at most once a day
whether a newer release exists, and shows an "Update: X.Y.Z" indicator in the status bar when there is one.
The request carries nothing about you or your files: GitHub sees your IP address, as with any request, and
Editora's version in the User-Agent. Switch it off under Settings → Advanced → Updates, or start with
`-Deditora.updateCheck=off`. Everything else Editora sends over the network is listed in the FAQ of the
[user docs](https://editora-project.dev/docs/faq/).

## Build from source

Requires JDK 25 or newer. The Maven wrapper is included (`mvnw.cmd` on Windows); plain `mvn` works too.

```bash
./mvnw javafx:run                 # run the app
./mvnw test                       # run the tests
./mvnw -Pfatjar package           # runnable jar: java -jar target/Editora-<version>.jar
./mvnw clean -Pdist package       # native installer under target/dist/ (DMG, MSI, DEB + RPM)
```

Keep the `clean` in a `dist` build. The fat jar bundles JavaFX for the build host's platform only,
and prints a harmless `Unsupported JavaFX configuration` warning on startup because it runs from
the classpath. The AOT cache, the Linux tarball, the AppImage and the opt-in native-image experiment
are covered in [`docs/building-and-packaging.md`](docs/building-and-packaging.md) and
[`docs/native-image-staticfx.md`](docs/native-image-staticfx.md).

## Command line

```
editora [options] [FILE[:LINE[:COLUMN]] ...]
editora --diff-ui LEFT RIGHT
command | editora -

  --config-dir <path>   Use <path> as the config directory (or set EDITORA_CONFIG_DIR)
  --dev                 Dev mode: use ~/.editora-dev (separate from production config)
  --project[=]<dir>     Open <dir> as a project (only when Projects are enabled)
  --new-file[=name]     Open a new buffer instead of the Welcome page (optionally named)
  --single-window[=project]  Open just one window (the named project, else the no-project window)
                        instead of restoring all windows; doesn't change the saved layout
  --no-session          Open only the files given here; don't restore the saved session
  --new-instance        Start a separate editor process instead of handing this launch
                        to the one already running with the same config directory
  --diff-ui LEFT RIGHT  Compare two files or directories in a standalone diff window
  --wait, -w            Return only when the files given are closed, for git's core.editor and $EDITOR
  --zen                 Start in Zen (distraction-free) mode (session only)
  --expert              Start in Expert mode: like Zen, but keeps the editor view (session only)
  --simple              Start in Simple UI mode (minimal chrome; session only)
  --ade                 Open the ADE, the agent sessions window (alpha), instead of the IDE
  --minimized           Start the ADE behind its tray icon (implies --ade); what start at login runs
  --disable-plugins     Start with every plugin switched off (session only)
  --report              Write a redacted problem report to the current folder and open a GitHub issue for it
  --version, -v, -V     Print the version and exit
  --help, -h            Print help and exit
```

File and `--project` arguments are additive: the previous session restores, then the given files
open on top and the caret jumps to any `LINE:COLUMN`. A second launch is handed to the running
instance (its files, its `--new-file` buffer or its `--diff-ui` comparison open in a window there) unless
`--new-instance` or `--disable-plugins` is given. An option not listed above is an error: nothing starts
and the exit status is 2. Every argument after `--` is a file, also one whose name starts with a dash. When something goes wrong, **Help → Report a Problem…** (or
`editora --report` when Editora will not start) prepares the debug log for a bug report. The command-line page in the
[user docs](https://editora-project.dev/docs/) has the details and the launcher's location per package.

## Configuration

Preferences live in `~/.editora/settings.json`; session state, recent files, bookmarks, breakpoints,
personal notes, saved SFTP connections and macros are JSON files beside it. Choose another folder
with `--config-dir <path>` or `EDITORA_CONFIG_DIR`, or pass `--dev` to run a development instance on
`~/.editora-dev/` alongside your everyday editor (`--config-dir` wins over `--dev`, and `--dev` over the
variable). The configuration page in the
[user docs](https://editora-project.dev/docs/) lists every file and setting.

## Plugins

A curated, signed registry of ready-to-install plugins lives at
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins); the
[plugins page](https://editora-project.dev/plugins/) lists them. Enable plugins in Settings → Plugins,
then **Browse plugins…**. Plugins run with full trust (no sandbox), so install only ones you trust.
To write your own, start with [`docs/plugins.md`](docs/plugins.md) and
[`examples/example-plugin/`](examples/example-plugin/).

## How it's built

Editora is written with [Claude Code](https://claude.com/claude-code): 3,951 of its 4,189 commits (94%, as of
November 2026) are co-authored by Claude. The instructions it works under are in the repository, in
[`AGENTS.md`](AGENTS.md) and [`CLAUDE.md`](CLAUDE.md), and the [architecture docs](docs/README.md) it keeps up to date.
What keeps the code honest is enforced by the build, not promised:

- **Null safety and likely bugs are build errors.** Every package is checked by NullAway in JSpecify mode, with no
  suppressions in the main code, and by Error Prone's error-level checks plus 20 of its bug-class warnings
  (non-atomic volatile updates, locale-dependent case folding, a collection changed while iterated, …).
- **Architecture rules are tests.** 36 guard test classes fail the build when, for example, the editor package
  depends on the UI, a source file passes the size cap, a test sleeps instead of waiting for what it waits on, or a
  message is missing from one of the eleven languages.
- **Every bug fix ships with a regression test** that fails before the fix and passes after it.
- **No change may make Editora slower.** A change on a hot path is measured against `master` before its pull request
  opens, and a frame-budget test runs in CI.
- **Changes reach `master` through pull requests and CI**, release version bumps aside.

What it has not fixed yet: some classes are still too large. The size cap is 7,000 lines, and `MapSurface` (6,912) and
`LspCoordinator` (6,064) sit just under it; 22 source files are over 3,000 lines. The three largest
(`MainController`, `EditorBuffer`, `DapManager`) were split below 3,800 lines in November 2026, and the next
cleanup does the same for these.

## Contributing

[`CONTRIBUTING.md`](CONTRIBUTING.md) has the workflow and the conventions a change must follow; the
developer documentation in [`docs/`](docs/README.md) covers architecture, performance rules, an
extension cookbook and the build, test and release guides. Coding agents start at
[`AGENTS.md`](AGENTS.md). Run `./mvnw spotless:apply` before committing and `./mvnw verify` before
pushing. A feature-organized sample corpus for manual testing is under [`samples/`](samples/README.md).

The user guide lives in [`user-docs/`](user-docs/README.md): the website copies it, and release builds ship it for
Help ▸ Documentation. Feature pages and news live in the
[website repository](https://github.com/adriandeleon/editora-website).

## Releases

A pushed `vX.Y.Z` tag builds native installers and fat jars for Linux (x64, arm64), macOS (x64,
arm64) and Windows (x64) on a GitHub Actions matrix and publishes them with
[JReleaser](https://jreleaser.org); a `-rcN` suffix publishes a pre-release. The steps are in
[`docs/release.md`](docs/release.md).

## License

[MIT](LICENSE) © 2026 Adrián Arturo De León Saldivar

Editora bundles third-party libraries, fonts, snippets and TextMate grammars under their own
licenses. See [NOTICE](NOTICE) for attributions.
