# 0023 — The ADE: a second window profile over shared sessions and per-folder services

**Status:** Accepted (2026-12-08), being built on `feat/ade`. Supersedes, narrowly, "no second shell" in
[agent-harness-plan.md](../agent-harness-plan.md#folded-in-from-the-harness-mode-proposal-2026-12-06) (2026-12-06).

## Context

On 2026-12-06 the "Editora Harness Mode" proposal asked for an agent-first shell (`editora --harness`): an
`ApplicationMode`, a `ShellManager` and a `WorkspaceContext` pulled out of the IDE window. adl folded the useful parts
into the IDE and listed **"a second shell"** under *Not taken*. That refactor of `App` and the main window was large,
and Editora already had layout modes (`--zen`, `--simple`, `--expert`, `--diff-ui`). So the agent-first view became
one more layout of the same window (`view.agentLayout`). Buffers, language servers and the running chat survive a
switch by construction. The [harness view review](../harness-view-review-2026-12-06.md) of that layout counted this as
the proposal's "Continuity" goal, met without a second shell.

That layout still assumed one window per project and one chat per window:

- `AgentCoordinator` held the live chat and built the `AgentPanel` itself.
- Language servers, Git, test runs and the MCP bridge were the window's: a folder was "open" only while a window had
  it.
- An agent could not work in a git worktree that no window showed, and a second chat could not run beside the first.

The agent UIs Editora is compared with had all moved to sessions run in parallel, a worktree per session, and one
list showing which session needs you. On 2026-12-08 adl reopened the question, narrowly: a session service and
per-folder project services, with a window built for sessions on top of them ([ade-plan.md](../ade-plan.md)).

## Decision

Editora gets a second **window profile**, the **ADE** (Agentic Development Environment). It is a session-first
window: a sessions sidebar, the chat's transcript and composer, and one side pane. It runs in the same process as
the IDE windows and over the same services. Each profile can run alone, or both side by side, and each opens the
other.

### What was reopened

Only these three were reopened:

- **A session service.** A chat is an `AgentSession` that knows no panel. It reaches what it runs in through
  `AgentSession.Place`, its `TranscriptModel` can have any number of views, and `SessionCatalog`
  (`sessions/index.json`) is the one list of chats.
- **Per-folder project services.** `ProjectServicesRegistry` hands out ref-counted leases on one
  `ProjectServices` set per canonical folder: Git, a headless language-server manager, diagnostics and test runs.
  With no IDE window on the folder, a windowless MCP bridge serves it.
- **A second window kind on top of the two.** `AdeController`, opened by `editora --ade`, **Start with** or
  Window ▸ Open ADE.

### What still holds

- **No shell abstraction.** There is no `ApplicationMode`, `ShellManager` or `WorkspaceContext`. `App` and the boot
  path are unchanged for an IDE launch. `MainController` stays one per IDE window, and its window is not taken apart.
- **The IDE's agent panel stays.** The AI Agent panel and its agent layout are still the IDE's own agent-first mode.
  The ADE is another UI for the same chats, not a replacement.
- **One process.** The ADE is not a second app or a second JVM. `SingleInstance` forwards `--ade` to the running
  instance, which opens the ADE or brings it forward.
- **One config.** There is one configuration folder: one `SharedConfig`, one `settings.json`, one keymap, one Local
  History and one session catalog. The ADE adds only its own window state, `ade-state.json`, beside the IDE's
  `session.json`.

### The accepted decisions (adl, 2026-12-08)

1. Reopen "no second shell" narrowly: the session service and per-folder project services only.
2. The name is "ADE", and the flag is `--ade`.
3. A new session on a Git project gets a worktree on `agent/<name>` by default. The
   [UX comparison](../ade-ux-comparison-2026-12.md) kept the default and made it a visible choice in the composer,
   remembered per project (planned, M5).
4. "Start with" defaults to the IDE, so a launch without `--ade` is unchanged.
5. With no IDE window on a file, an agent's edit goes to disk, with a Local History copy first. A file an IDE window
   shows is still edited in that window's buffer.
6. Milestone PRs go against `feat/ade`, which merges into `master` after the next release.
7. The IDE panel's Chats list shows the same session catalog as the ADE's sidebar.

The UX comparison reversed none of these. It added decision 8, the sidebar's lifecycle groups
([ade-plan.md](../ade-plan.md#decisions-adl-2026-12-08)).

## Alternatives considered

- **Keep "no second shell": the IDE's agent layout as the only agent-first UI.** It cannot be the whole answer. It
  shows one chat per window, inside a window built around editor tabs. A chat on a worktree needs a window on that
  worktree, with all its services. It stays as the IDE's mode.
- **The proposal's full second shell** (`ApplicationMode` / `ShellManager` / `WorkspaceContext`). Still not taken.
  The ADE needs shared sessions and per-folder services, not an abstraction over what a window is. Those two pieces
  are smaller than the shell refactor, and the IDE window keeps working unchanged on them.
- **A separate app or process,** as Claude Code Desktop and the Codex app are. It would duplicate the language
  servers, Git and settings, and it would need its own protocol to share live chats with the IDE. JetBrains withdrew
  its standalone Air app for an in-IDE workspace, and Air's sessions on projects with no open window lose code
  search, inspections and debugging.
- **An agent workspace inside the IDE window only** (JetBrains Air in the IDEs). Editora already had that: the agent
  layout. It does not give parallel sessions on worktrees.
- **A separate window over shared sessions in one process** (VS Code's Agents window). **Taken.** It keeps what made
  VS Code's choice work: sessions shared with the IDE (Open in Editor / Open in Agents Window over one list), and the
  IDE's own diff and inspections one click away.
- **A web or Electron UI.** A non-goal. The ADE is JavaFX and reuses the IDE's cells, styles, commands and keymaps.

The comparison behind these choices is in [ade-ux-comparison-2026-12.md](../ade-ux-comparison-2026-12.md). It asked
for a dogfood check before the ADE ships: two weeks of daily use, then a comparison with the IDE's agent layout. That
check now gates milestone M6.

## Consequences

- **Startup: the ADE costs nothing until it opens.** An IDE-only launch loads no ADE class and reads no
  `ade-state.json`.
  - Only `ui/AdeWindows` names `com.editora.ade` types in a way that makes HotSpot load them. `WindowManager` creates
    `AdeWindows` the first time an ADE window is asked for. The other ADE classes in `com.editora.ui` (`AdeSessions`,
    `AdePanes`, …) are reached only through it.
  - **Why it must be one class: the HotSpot verifier.** When the verifier checks a method, it loads every class it
    needs for an assignability check. A method that hands an `AdeController.Host` to `AdeController.open` therefore
    loads both types, even if the method never runs. So not even the host may live in `WindowManager`.
  - `WindowManager.ade()` only returns the `AdeController` that `AdeWindows.window()` gives. A return of the same type
    is checked by name, so it loads nothing.
  - `AdeClassesNotLoadedTest` guards the rule. It starts the editor in a child JVM with `-Xlog:class+load` and fails
    if `AdeWindows` or any `com.editora.ade` class loads.
- **Memory: one JVM, but per-worktree language servers.** The ADE adds a window, not a process. The cost is the
  language servers: a worktree is its own folder with its own `ProjectServices`, and a Java worktree has its own
  jdtls (1.0–1.3 GB settled, about 1.9 GB while indexing). jdtls cannot share an index between worktrees. The
  measurements and the proposed cap by machine RAM are in
  [ade-lsp-memory-2026-12.md](../ade-lsp-memory-2026-12.md). Language servers still stop 3 minutes after their last
  document closes. A set of services closes 10 minutes after its last lease (`ProjectServicesRegistry.IDLE_CLOSE`).
  Releasing idle agents and capping heavy servers are M5 work.
- **Shared services, adopted and never duplicated.**
  - An IDE window with a local project takes a lease on its folder's set. A window opened on a folder that an ADE
    session already holds adopts that set's `GitService` and test tracker. Its own `LspManager` joins the running
    servers (`LspManager.shareable`), so jdtls does not import the project twice.
  - `GitService`'s "latest call wins" reads are per service. They rely on `WindowManager` keeping one IDE window per
    project.
  - The debugger stays per window. With no window, the window-only agent tools (`Tool.NEEDS_WINDOW`) are not offered.
  - Details: [ade-m2-project-services.md](../ade-m2-project-services.md).
- **One catalog for both windows.**
  - `SessionCatalog` replaces `agent-sessions.json` as the list of chats. The old file is still written as a mirror
    for a downgrade, but nothing reads it for a list.
  - Every catalog write, the IDE's and the ADE's, is a task on one ordered chain (`SharedConfig.sessionCatalog`).
  - A live chat runs one agent: opening it elsewhere brings forward the window that runs it
    (`WindowManager.showLiveChatElsewhere`) and starts no second agent.
- **The quit rule changes.** The app quits when the last window of either kind closes. An IDE-only app still quits
  through JavaFX's implicit exit, as before. The ADE's side is explicit (`WindowManager.adeClosed`).
- **ADE-only commands.** The `ade.*` and `tool.ade*` commands are registered only in the ADE window.
  `CommandSweepFxTest` requires every keymap chord to name a command that an IDE window registers. Until the sweep
  knows about ADE-only commands, those commands have no default chords.
- **Two surfaces to keep in step.** A change to the agent's transcript, permissions or chat lifecycle now has two
  views: the IDE's `AgentPanelView` and the ADE's `AdeTranscript`. Both must be tested.
- **Reversible at the window.** The ADE is reached only through `--ade`, Start with and Window ▸ Open ADE. If the
  dogfood check goes against it, the window can be dropped. The session service and the project services would stay,
  because the IDE uses them too.

The subsystem as built is described in [subsystems/ade.md](../subsystems/ade.md).
