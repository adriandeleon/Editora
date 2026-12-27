# Developer documentation

Guides for working **on** Editora. The user guide lives in [`../user-docs/`](../user-docs/README.md) (the
website copies it, and release builds ship it for Help ▸ Documentation); feature pages and news live in the
separate website repository. This folder is for contributors.

The root [`AGENTS.md`](../AGENTS.md) is the concise operational guide. These pages hold the durable
architecture and contributor guidance; the exhaustive historical notes are preserved in
[`reference/`](reference/README.md). When documentation disagrees with the code, the code wins.

## Start here

- [architecture.md](architecture.md) — module map (with diagrams), boot path, the multi-window
  model, the `EditorBuffer`/`TabContent` abstraction, and the recurring patterns.
- [conventions.md](conventions.md) — the rules a change must follow (commands, settings, i18n,
  schema, formatting, worktrees). See also [`../CONTRIBUTING.md`](../CONTRIBUTING.md).
- [performance.md](performance.md) — the hot paths and the discipline that keeps the editor
  responsive. Read before touching highlighting, overlays, the gutter, or scrolling.
- [glossary.md](glossary.md) — the recurring Editora-specific terms in one place.
- [gotchas.md](gotchas.md) — the non-obvious traps (JPMS opens, macOS classloader, the
  headless-AWT guard, the texture-pool black window, …) with symptom and fix.
- [diff.md](diff.md) — concise guide to opening, reviewing, applying, and testing comparisons.
- [pauta.md](pauta.md) — the Pauta edition Editora works toward, `pauta.json` and its exceptions, the
  conformance helper and the Pauta window, and what a change that touches a rule must update.
- [road-to-1.0.md](road-to-1.0.md) — the goals, release gates, milestones and open decisions for Editora 1.0.
- [claude-code-review-backlog.md](claude-code-review-backlog.md) — the ranked backlog for Claude Code
  integration and first-class code review, with the decisions taken so far.
- [ade-plan.md](ade-plan.md) — the ADE (Agentic Development Environment) window profile: plan, decisions,
  milestones, branch strategy (`feat/ade`), and the index of its companion design docs.
- [mcp-refactor-tools.md](mcp-refactor-tools.md) — plan: rename, call and type hierarchy, implementations, code
  actions and formatting for agents over MCP (the answer to JetBrains' IDE CLI), with its decisions.

## How-to

- [native-image-staticfx.md](native-image-staticfx.md) — the opt-in native experiment: isolation,
  metadata, building and running it, the RichTextFX acceptance gate and the benchmark tools.

- [extending.md](extending.md) — recipes: add a command, a setting, an LSP server, a DAP
  adapter, a language/grammar, a tool window, a Canvas overlay, a feature coordinator.
- [plugins.md](plugins.md) — the public plugin API (SPI + declarative manifest), building,
  packaging, and the registry. The full plugin catalog lives in the
  [editora-plugins](https://github.com/adriandeleon/editora-plugins) repo.
- [plugin-decorations-api.md](plugin-decorations-api.md) — design of plugin API level 2: decorators that
  colour text, wash ranges, report problems, and add inline notes and gutter marks.
- [guide-i18n-design.md](guide-i18n-design.md) — translating the user guide: `user-docs/i18n/<lang>/`, source
  hashes and the stale report, how the app links a translated page, the website's part, and the phases.

## Subsystem deep-dives

- [subsystems/ai.md](subsystems/ai.md) — AI providers, Codex and LM Studio adapter setup,
  action/session ownership, local inference, credential boundaries, and connectivity checks.

- [subsystems/ade.md](subsystems/ade.md) — the ADE agent sessions window (alpha, `feat/ade`): launch and Start
  with, `AdeController`/`AdeWindows`, where sessions run, the shared catalog, per-folder project services, side
  panes, the quit rule, threading, and the invariants and their tests.

- [design/ade/objectives.md](design/ade/objectives.md) — objectives in the ADE, an experiment off unless
  `-Deditora.adeObjectives=true`: what is built and why. Beside it, the blueprint it follows, the gap analysis with the
  decisions taken, and the comparison with the blueprint and its plan.

- [subsystems/window-coordinators.md](subsystems/window-coordinators.md) — window workflow owners,
  buffer completion, lifecycle boundaries and the production source-size ceiling.

- [subsystems/command-system.md](subsystems/command-system.md) — `Command`/`CommandRegistry`,
  the five keymaps + per-OS variants, `KeyDispatcher`, the keybinding editor.
- [subsystems/vim.md](subsystems/vim.md) — Vim mode: the pure engine, the key layer in front of the
  keymap, one undo history, the Neovim-recorded test cases.
- [subsystems/collaboration.md](subsystems/collaboration.md) — live collaboration: the OT sync core, documents
  and projects over one connection, TLS and SSH-key admission, guests' language features, sharing through an SSH
  host.
- [subsystems/config-and-migrations.md](subsystems/config-and-migrations.md) — the config dir,
  `SharedConfig`/`ConfigManager`, `ConfigWriter`, and schema versioning + migrations.
- [subsystems/crash-recovery.md](subsystems/crash-recovery.md) — recovery copies of unsaved buffers,
  per-process session locks, when a copy is taken and dropped, and the offer on the next launch.
- [subsystems/navigation.md](subsystems/navigation.md) — ranking (`FuzzyMatch`), the server-free
  symbol index, Search Everywhere, and the flow features (recent locations, peek, sticky scroll).
- [subsystems/project-map.md](subsystems/project-map.md) — the Project tool window's Canvas-based
  Miller-column navigator, interaction contract, layout, filtering, preview, and threading model.
- [subsystems/code-review.md](subsystems/code-review.md) — local review threads: the model, how they follow
  their lines, where they are kept, and what is still to build.
- [subsystems/diff-and-merge.md](subsystems/diff-and-merge.md) — loss-aware diff text, background
  computation, refresh guards, patch-set, repository, and directory review, Git hunk actions, ancestor-aware
  merge, and accessibility.
- [subsystems/remote.md](subsystems/remote.md) — remote (SFTP) folders as projects, the one-window-per-
  project connection model, the not-connected state, and running commands on the host (off by default).
- [subsystems/deployment.md](subsystems/deployment.md) — deployments: a local project copied to an SSH host
  before a run (manifest + one tar stream, only Editora's own files removed) and run there, per configuration.
- [subsystems/terminal.md](subsystems/terminal.md) — the integrated terminal (in progress): the port from
  Termina, connectors, the view, palettes derived from editor themes.
- [subsystems/encryption.md](subsystems/encryption.md) — encrypted files: gpg runs, locked loads, the save
  seal, the recipient picker, and the privacy guard every text-copying feature must ask.
- [subsystems/lsp-and-dap.md](subsystems/lsp-and-dap.md) — Language Server + Debug Adapter
  integration, and the `process/ProcessRegistry` lifecycle that owns spawned servers.
- [subsystems/log-viewer.md](subsystems/log-viewer.md) — level detection, the record-aware filter,
  tail-follow offsets and rotation, and the rules a filtered view depends on.
- [subsystems/git-log.md](subsystems/git-log.md) — the Git Log's paging, graph layout, history
  search syntax and argv safety, file history across renames, and tags.
- [subsystems/github.md](subsystems/github.md) — the `gh` availability probe and its states, the four
  call lanes and cancellation, tool-window gating, and how oversized logs and diffs are reported.
- [subsystems/templates.md](subsystems/templates.md) — file templates and New ▸ <type>: the template
  JSON format and syntax, where templates come from, the plan-then-write apply, and the name rules.
- [subsystems/settings-sync.md](subsystems/settings-sync.md) — syncing snippets, abbreviations,
  templates and the dictionary through a Git repository: the round, the base ref, the guards, the
  triggers and which thread writes what.
- [subsystems/http-scripts.md](subsystems/http-scripts.md) — HTTP Client `@assert`/`@capture` checks,
  JavaScript response handlers on Node.js (shim protocol, trust, permission model), session variables, and the
  `editora http` command line.
- [subsystems/java-editing.md](subsystems/java-editing.md) — Java typing/completion pipeline,
  completion sessions, imports, signature help and undo, timing, the limits JDT LS owns, and the tests
  and probes.

## Decisions

- [decisions/](decisions/README.md) — architecture decision records: the *why* behind the
  unusual choices (the RichTextFX fork, native-CLI git, JSON settings, TextMate highlighting,
  in-scene overlays, the headless-AWT guard, multi-window config, feature coordinators, the
  plugin classloader, the headless test platform, the ADE window profile).

## Build, test, ship

- [building-and-packaging.md](building-and-packaging.md) — run, dist/jpackage, the AOT cache,
  fat jar, the per-OS Prism pipeline.
- [dependencies.md](dependencies.md) — the vendored/forked/repackaged deps (the RichTextFX fork,
  tm4e) and the moditect story.
- [testing.md](testing.md) — pure tests, the headless-FX harness (JavaFX's built-in Headless
  platform), the JaCoCo floors.
- [release.md](release.md) — cutting a release and the CI matrix.
- [screenshots.md](screenshots.md) — the website's and README's screenshots: the headless 2x harness, the
  runner and its command scripts, where the pictures go.

## Detailed reference

- [reference/](reference/README.md) — exhaustive command, release, architecture, convention, and
  packaging catalogs retained for established subsystem details and implementation history, with the
  dated records: the code-navigation roadmap and the native experiment's results.
