# Editora Agent: a native coding harness (plan, 2026-12-04)

Status (2026-12-05): milestones 1–4 built on `feat/editora-agent`, in the first PR. Code actions and the
formatter (listed under milestone 4) are not tools yet; they move to the next PR with run, test and debug. The
DeepSeek list prices in `AgentProviders` need checking against DeepSeek's pricing page. Decisions are at the end.

## What it is

Today Editora has three AI pieces:

- **AI Actions** (`AiCoordinator` → `AiService` → `AiClient`): one request, one streamed answer, no tools.
- **AI Agent panel** (`AgentCoordinator` → `AcpClient`): a front end for someone else's agent loop
  (Claude Code, Codex, OpenCode, …) running as a child process over ACP.
- **MCP server** (`McpTools` → `McpBridge`): Editora's buffers, LSP, Git, tests and debugger as tools for
  outside agents.

The **Editora Agent** is the missing fourth piece: Editora runs the agent loop itself, against any
OpenAI-compatible model (DeepSeek first, for cheap testing), with Editora's own tools called in-process.
The aim is not a Claude Code clone. The aim is the agent that only an editor can be: it sees unsaved
buffers, gets LSP diagnostics after every edit without a build, checkpoints each turn in Local History,
and shows its changes as undoable buffer edits.

## The edge over terminal agents

Terminal agents (Claude Code, Codex, OpenCode) are portable, headless and heavily tuned, and Editora
keeps supporting them through ACP. The Editora Agent earns its place only through what an editor
can do that a terminal cannot. Every milestone below is ranked by these points, not by loop polish.

1. **It sees what the user sees, live.** Unsaved buffers, not the last save. The active file, caret,
   selection, open tabs, recent locations and the paused debugger frame tell it what "this" means.
2. **It understands code semantically.** LSP definitions, references, symbols, hover types and
   workspace symbols replace grep-and-read. Cheaper in tokens, more accurate, and it matters most for
   cheap models, which get lost in grep output.
3. **It sees runtime state.** Debugger frames and variables, test results, the log viewer and HTTP
   Client responses: it reasons about what happened, not only what the code suggests.
4. **It verifies without a build.** Each edit comes back with fresh diagnostics in about a second; a
   terminal agent must compile or run tests to learn the same.
5. **It edits semantically.** LSP rename, code actions (add import, implement methods) and the project
   formatter are consistent by construction; cross-file search/replace is where cheap models fail most.
6. **The user stays in control.** Edits are undoable, unsaved buffer edits grouped per turn: review as
   a diff, undo one turn, keep one hunk. The user can fix a line mid-task and the agent sees it on its
   next read (the stale-write guard makes that safe, not racy).
7. **It answers in the editor, not only in chat.** Review comments on lines, proposal diffs, TODOs,
   gutter markers, a Project Map layout of "the five places this flows through".
8. **It spends fewer tokens.** Outlines instead of whole files, diagnostics instead of build logs,
   references instead of grep hits. Lower cost, and a smaller, cleaner context for a small model.
9. **It gets the editor's reach for free.** SSH, WSL and container projects, and later a visible guest
   in a live-collaboration session.

The flagship flows that follow from these, which no terminal agent can offer:

- **Debug the failing test:** set a breakpoint, run the failing test under the debugger, read the
  frame and variables at the failure, fix, rerun.
- **Fix what I'm looking at:** "fix the warnings here", "why is this null?" with no pasted context,
  resolved from the caret, the diagnostics and the paused frame.
- **Review with me:** walk a change set in the review UI and post line comments the user approves.

## Shape: an ACP agent that runs in-process

The Editora Agent speaks ACP, like every other agent, but over an in-memory transport instead of a
child process's stdio. It becomes one more row in `AcpAgentRegistry`:

```
EDITORA("editora", "Editora Agent", <in-process>)
```

Why ACP and not a direct Java interface:

- **The whole UI comes free.** `AgentPanel`, the transcript, tool-call rows, the plan view, the
  permission dialog, the model and mode pickers (`configOptions`), session resume and history all
  already work for ACP agents.
- **The write rules come free.** File reads and writes go through `fs/read_text_file` /
  `fs/write_text_file`, so `AcpFsGuard`, `ServedText` (no stale overwrite), `AgentFileWrites`
  (encoding, BOM, Local History snapshot), undoable buffer edits and `AgentChangeSets` (per-turn
  change sets) apply unchanged. None of that safety code gets a second copy.
- **It can later run standalone** (`editora acp`) as an agent for Zed, JetBrains or any ACP client.

The cost is one seam in `AcpClient`: today `start()` always spawns a process. It gets an
`AcpTransport` (process stdio, or a pair of in-memory pipes to an `EditoraAgent` running on a daemon
thread). The JSON-RPC loop, framing and request dispatch stay as they are.

Editor tools that ACP has no method for (diagnostics, LSP, Git, tests, debugger) are called
in-process through a new public facade in `com.editora.mcp`, so they keep `McpTools`' schema checks
and `McpAccess` rules (project containment, refused safety commands).

```
AgentPanel ── AgentCoordinator ── AcpClient ══(in-memory ACP)══ EditoraAgent (com.editora.harness)
                  │  fs/read, fs/write, request_permission ◄──────────┤
                  │                                                   ├── AgentLoop ── ModelClient ── HTTPS ── DeepSeek / OpenRouter / LM Studio / …
                  └── McpBridge (window) ◄── EditorTools facade ◄─────┘
```

## Package `com.editora.harness` (new, `@NullMarked`)

| Class | Job |
|---|---|
| `EditoraAgent` | The ACP server side: `initialize`, `session/new`, `session/prompt`, `session/cancel`, `session/set_config_option`; emits `session/update`. |
| `AgentLoop` | One turn: request → stream text/thoughts → collect tool calls → run them → append results → repeat. |
| `ModelClient` | OpenAI-compatible chat completions **with tools**: streams `tool_calls` deltas and assembles them, reads `reasoning_content`, reads `usage`. Reuses `LazyHttpClient`, `SseParser`, `AiEndpoints`, the idle watchdog and the cleartext-key refusal from `com.editora.ai`. Anthropic Messages is a second adapter later. |
| `ToolRegistry` / `Tool` | Tool schemas and execution; each tool returns text for the model plus a short title for the panel row. |
| `ContextBuilder` | System prompt and first-turn context. |
| `Compactor` | Keeps the conversation inside the model's window. |
| `TurnBudget` | Step cap, token and cost caps, repeated-call detection. |

Pure parts (request building, tool-call delta assembly, compaction, edit matching) are unit-tested
without FX, like `AiRequests`.

## The loop

1. The user prompts. The cached prefix (system prompt, tool rules, project root, OS, `AGENTS.md` /
   `CLAUDE.md`) never changes within a session. After it, each prompt carries a short **editor state**
   block: active file, caret line and enclosing symbol, selection, open tabs, and, while a debug
   session is paused, the current frame. It is small (no file bodies) so "this" resolves without the
   user pasting anything; the agent reads more through tools.
2. `ModelClient` streams the reply. Text goes out as `agent_message_chunk`, reasoning as
   `agent_thought_chunk`.
3. Each tool call goes out as `tool_call` (pending), runs, then `tool_call_update`
   (completed/failed) with a short result.
4. The results go back to the model. Repeat until a reply has no tool calls.
5. Stop early on: Stop button (`session/cancel`), step cap (default 40), session cost cap, or the same
   failing call three times in a row (the model is told why it stopped).

Cheap models need a forgiving loop: malformed tool JSON is answered with a tool error that quotes the
schema, never a crash; an unknown tool name gets the nearest real one suggested (as `McpTools` already
does for argument names).

## Tools

Listed in the order they matter. The tool descriptions and system prompt steer the model to the
semantic tools first (outline before whole file, references before grep), because that is where the
token savings and the accuracy come from. "New" marks a bridge call `McpBridge` does not have yet.

**Navigate semantically** (milestone 3)

| Tool | Backed by | Notes |
|---|---|---|
| `outline(path)` | `document_symbols` | Symbols with line ranges: the default first look at a file. |
| `read_symbol(path, name)` | symbols + buffer | Just one method or class body. New. |
| `definition`, `references`, `hover`, `workspace_symbols` | `McpBridge` LSP calls | Hover gives resolved types without reading the declaring file. |
| `read_file(path, offset?, limit?)` | ACP `fs/read_text_file` | Live buffer text wins; numbered lines; large files paged. |
| `search(pattern, glob?)` | `find_in_files` | For text that is not a symbol (strings, config, comments). |
| `list_files(glob?)` | project file index | Respects `.gitignore` and hidden-file settings. New. |
| `diagnostics(path?)` | `McpBridge` | |
| `git_status`, `git_diff`, `local_history` | `McpBridge` | |

**Edit and verify** (milestone 4)

| Tool | Backed by | Notes |
|---|---|---|
| `edit_file(path, old, new, all?)` | read + ACP `fs/write_text_file` | Exact match, must be unique unless `all`; on no match, the result shows the closest lines. |
| `write_file(path, content)` | ACP `fs/write_text_file` | New files, or full rewrites of small ones. |
| automatic diagnostics | `McpBridge` | **Appended to every edit result**, after the language server settles (bounded wait), limited to new problems in the edited files. |
| `rename_symbol(path, line, col, new_name)` | LSP rename | Applied as one undoable multi-file edit through the same write path. New. |
| `code_actions(path, line)` / `apply_code_action(id)` | LSP code actions | Add import, implement methods, quick fixes. New. |
| `format(path, range?)` | the configured formatter | New. |

**Run, test and debug** (milestones 5 and 6)

| Tool | Backed by | Notes |
|---|---|---|
| `run_command(cmd, timeout?)` | process in the project folder | Needs a permission (below). Output capped, tail kept. |
| `run_tests(target)` | test runner | A test at a location, a class, or a run configuration, not only the full suite. New. |
| `test_results` | `McpBridge` | Failures with messages and locations. |
| `debug_test(target, breakpoints)` | debugger | Runs a test under the debugger with the given breakpoints; returns when paused or finished. New. |
| `debug_state`, `evaluate(expr)` | `McpBridge` / debugger | Frames, variables, and expressions at the paused frame. `evaluate` asks permission (it can run code). |
| `debug_continue`, `debug_stop` | debugger | New. |

**Answer in the editor** (milestone 7)

| Tool | Backed by | Notes |
|---|---|---|
| `add_review_comment` | review comments | Line comments the user resolves like any other. |
| `propose_edit` | `ProposalPane` | An edit the user accepts or rejects, for Ask mode and for "suggest, don't change". |
| `show_on_map(symbols)` | Project Map | Lays out the cards an answer is about. New. |

`save_buffer` is **not** a tool: edits stay unsaved in buffers until the user saves, exactly as
for ACP agents today. Tests that `run_command` starts read files from disk, so the loop saves the
buffers it edited (and only those) before a command runs, and says so in the tool row.

## Modes and permissions

Exposed as ACP modes, so the existing mode picker shows them:

- **Ask**: every edit and every command asks through `session/request_permission`.
- **Edit** (default): edits apply at once as undoable buffer edits (recorded in `AgentChangeSets`
  and Local History); commands ask, with "always allow this command prefix for this session".
- **Plan**: read-only tools only.

No OS-level sandbox in v1; `run_command` is never silent. `McpAccess.SAFETY_COMMANDS` stay refused.

## Context and cost

- **Compaction**, in order: drop the bodies of old tool results (keep a one-line stub), then
  summarize the oldest turns with the same model. Triggered at about 75% of the model's window
  (a setting, prefilled per known model).
- **Prompt caching:** keep the system prompt and tool list byte-identical across turns so DeepSeek's
  automatic cache hits. Never put timestamps or changing state in the prefix.
- **Cost meter:** `stream_options.include_usage` gives tokens per request; a small per-model price
  table (input, cached input, output) turns that into money, shown in the panel's status line, with a
  per-session cap (default $0.50).

## Settings

- Provider presets for the agent: **DeepSeek**, **OpenRouter**, **LM Studio / Bionic**, **Custom
  OpenAI-compatible**. A preset fills endpoint and a model list; all are editable.
- The API key lives in `ApiKeyVault`, never in `settings.json`.
- Model, context window, step cap, cost cap, default mode.
- Additive settings migration only. The agent sits behind the master AI switch like the rest.

## Delivery (one feature branch, one PR, commits per milestone)

Ranked by the edge list above: each milestone adds something a terminal agent cannot do.

1. **Transport seam.** `AcpTransport` in `AcpClient`; the existing process agents behave exactly as
   before (regression tests on the current ACP suite).
2. **Talk with editor state.** `EditoraAgent` + `ModelClient` streaming text and reasoning, the editor
   state block, the cost meter and caps. Settings and key storage. "Explain what I'm looking at" works
   with no tools.
3. **Navigate semantically + Plan mode.** Outline, symbol reads and LSP first; read, search, Git and
   diagnostics.
4. **Edit and verify.** `edit_file`, `write_file`, automatic diagnostics, LSP rename, code actions,
   format; Ask and Edit modes. Flagship: "fix the warnings here".
5. **Run and test.** `run_command` with permissions, save-before-run, targeted `run_tests`,
   `test_results`.
6. **Debug the failing test.** `debug_test`, `debug_state`, `evaluate`, continue and stop. Flagship.
7. **Answer in the editor.** Review comments, proposals, Project Map layouts. Flagship: "review with me".
8. **Endurance.** Compaction, repeated-call detection, cancel mid-tool, malformed-call recovery tuned on
   the probe results.
9. **Docs.** `docs/subsystems/ai.md` section, user guide page, command docs.

Milestones 1–4 are a usable agent and the natural place to stop and measure against OpenCode on the
same model before going further.

## Testing

- **Loopback fake model server** (the existing pattern in the AI tests) that replays scripted streams:
  text, split tool-call deltas, malformed JSON, `finish_reason: length`, slow first token, mid-stream
  disconnect. Every loop path is tested without a paid call.
- **Pure tests:** tool-call delta assembly, edit matching (unique, ambiguous, whitespace drift),
  compaction, budget.
- **In-process ACP tests:** `AcpClient` ↔ `EditoraAgent` over the in-memory transport, reusing the
  existing coordinator test host.
- **Opt-in live probe** like `CodexAiProbeTest`: `-Dgroups=probe -Deditora.harness.probe=true`, a
  handful of small tasks on `samples/` against the configured model, with a hard cost cap. This also
  gives a fair comparison with OpenCode on the same model. The tasks include the flagship flows (fix
  the warnings in a file, rename across files, find a bug with the debugger) and record tokens, cost,
  steps and success per run, so each edge claim above is measured, not assumed.
- **Perf:** nothing loads until the Editora Agent is chosen; the perf gate must show no startup or
  idle change.

## Decisions (adl accepted the recommendations, 2026-12-04)

1. **Shape: in-process ACP.** One transport seam in `AcpClient`; the panel wiring and write rules are
   reused, not copied.
2. **Settings: separate from AI Actions.** Own provider preset, model, key (in `ApiKeyVault`) and caps.
3. **Default mode: Edit.** Edits apply as undoable buffer edits; commands always ask.
4. **Scope of the first PR: milestones 1–4.** A usable agent with the semantic edge, then measured
   against OpenCode on the same model with the live probe. Run, test and debug (5–6), answering in
   the editor (7) and endurance (8) follow as the next feature PR, informed by those numbers. Docs (9)
   ship with each PR for what it adds.
5. **Standalone `editora acp`: later.** The transport seam keeps it possible; it is not planned now.

## Folded in from the "Harness Mode" proposal (2026-12-06)

adl received an outside design proposal, "Editora Harness Mode" (agent-first shell, `editora --harness`).
About 60% of it was already built by #2040–#2055. Its runtime, typed events, budgets, modes, tool cards,
approvals, @/slash composer and rich review exist. The rest is folded in here. adl's call, 2026-12-06:
fold in the good parts and build them in this order, as one PR.

**Not taken:**

- *A second shell* (`ApplicationMode` / `ShellManager` / `WorkspaceContext` pulled out of the window). It is
  a large refactor of `App` and the main window. Editora already has layout modes (`--zen`, `--simple`,
  `--expert`, `--diff-ui`), so the agent-first layout is one more layout of the same window. Switching
  then keeps buffers, LSP and the running session by construction.
  **Superseded narrowly on 2026-12-08 by [ADR 0023](decisions/0023-ade-window-profile.md):** the ADE window
  profile adds a session service, per-folder project services and a second window kind on top of them. The shell
  abstraction above is still not taken. The agent layout stays the IDE's own mode, in one process with one config.
- *A separate agent event stream / ACP "later".* In-process ACP (decision 1) is why the panel, write rules,
  change sets and permissions are shared by the Editora Agent and every outside agent. It stays.
- *Generic tool set as the pitch.* The ranking stays the editor edge above. The agent layout's on-demand
  panes are the native ones: diagnostics, diffs, tests, debugger.

**Taken, in build order (the next PR):**

1. **Run and test (milestone 5, pulled forward).** The proposal's MVP check ("ask the agent to fix a
   failing test, approve edits, run tests") cannot pass without it.
   - `run_shell(command, timeout?)` (`run_command` already runs an Editora command): a shell command in the project folder. Always asks in Ask and
     Edit modes, with "always allow this command prefix for this chat". Refused in Plan mode. The loop
     saves only the buffers the agent edited before the command starts. Output capped, tail kept.
     Stop (`session/cancel`) kills the process tree.
   - `run_tests(target?)`: the project's test command for a class or a single test (Maven, Gradle,
     npm/pnpm, pytest, cargo, go), the whole suite when no target is given. Same permission as a command.
   - `test_results`: the last run's failures with messages and locations, from the Tests tool window.
2. **Chats that survive a restart.** `session/load` instead of "Start a new chat": each chat is saved as
   JSONL under the config dir (messages, tool calls with results, usage, title, project root). A resumed
   chat replays the transcript into the panel. Side effects are never replayed: a tool call without a
   recorded result is marked "interrupted" and the model is told so.
3. **Compaction (from milestone 8).** At ~75% of the model's window: first stub out the bodies of old
   tool results, then summarize the oldest turns with the same model. `/compact` runs it by hand.
4. **Agent layout.** A window layout where the agent panel fills the centre. Opening a file, a diff, the
   terminal or the tests from a tool card opens it in a split beside the chat; a command and a status-bar
   toggle return to the normal layout. It is remembered per project. CLI: `--agent` opens a project in
   this layout, `--prompt "…"` sends a first prompt, `--resume` reopens the project's last chat.

**Later (from the proposal):** a sessions sidebar (merges with the searchable history leftover), worktree
isolation and concurrent chats, redacting secrets from tool output, checking the DeepSeek V4 model IDs and
prices against the official page.

**Status (2026-12-06):** all four built on `feat/agent-run-resume` as one PR, milestone 6 (debug the failing
test: `debug_test`, `debug_state`, `evaluate`, `debug_step`, `debug_stop`) and milestone 7 (answer in the editor:
review comments, `propose_edit`, `show_on_map` as an unsaved Map trail) added to it. #2067 was merged before
milestones 6 and 7 landed on it, so they went to the next PR together with milestone 8 (endurance: retries with
backoff, context-full recovery, continuation of cut-off replies, a nudge for empty ones, loop detection, and the
opt-in live probe `EditoraAgentProbeTest`). The probe has not been run yet; tune the loop on its numbers. Left from the proposal's list
for later: the sessions sidebar, worktree isolation, secret redaction, and
`run_shell` for remote projects.

**Sessions sidebar (2026-12-06):** built as the AI Agent panel's Chats column (its own PR): this project's chats
newest first with search, reopen, rename and delete; shown by itself in a wide panel (the agent layout) and
toggled from the header's clock. Left from the proposal: worktree isolation and concurrent chats, secret
redaction, `run_shell` for remote projects.

**Agent layout redesign (2026-12-06):** the layout became a per-window mode of its own (`AgentLayout`, saved with
the project) with one reading column, quiet steps, open edit cards, Workspace links, an agent status line and
default keys; review, screenshots and what was built in
[harness-view-review-2026-12-06.md](harness-view-review-2026-12-06.md).

**Worktree chats (2026-12-06):** adl chose a worktree per window over tabs of chats in one panel. Agent: New Chat in
Worktree… makes an `agent/<task>` worktree beside the repository, opens it in its own window in the agent layout and
sends the task; the main window's Chats column lists those chats with their state and offers Merge into <branch>
(commit, then merge) and Remove Worktree…. Its own PR. Left from the proposal: secret redaction, `run_shell` for
remote projects.

**Secret redaction (2026-12-06):** `SecretRedactor` hides secrets from everything the Editora Agent sends its model
(tool results, editor state, attached files), always on; writes holding a placeholder are refused. Its own PR.

**run_shell for remote projects (2026-12-06):** `run_shell` runs on the folder's own target through `ExecTargets`
(SSH host, WSL distribution, container), stopped there with `signalTree`. With it, every item taken from the Harness
Mode proposal is built.
