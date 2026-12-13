# ACP v2 in Editora: migration plan

As of 2026-12-13, at `8784d50fa` (master, with the ADE merged in #2392). This is a plan: nothing is built yet, and
decisions D1–D8 at the end are for adl. It follows idea 4 of
[UX comparison round 2](ade-ux-comparison-round2-2026-12-12.md#acp-where-the-protocol-is-going-and-what-editoras-client-handles).

## Summary

- **Nothing breaks yet.** ACP v2 has been in Preview since 2026-11-20. It is opt-in and not frozen. No date is given
  for it to become stable, and none for v1 to end. The migration guide expects v1-only agents and clients to "remain
  common for some time", and it recommends supporting both. Editora breaks only when an agent it runs stops speaking
  v1.
- **What matters to Editora is that the client's `fs/*` methods are gone.** Editora serves `fs/read_text_file` and
  `fs/write_text_file`, but no `terminal/*` method. (Round 2 said Editora serves both, which was wrong: see
  [`AcpClient.java:640`](../src/main/java/com/editora/agent/AcpClient.java).) Through those two methods, every
  external agent's edit gets the following today:
  - the unsaved text of an open buffer;
  - the edit applied to that buffer as one undoable change, which the user then saves;
  - a refusal when the buffer changed since the agent read it;
  - a Local History copy before a closed file is written;
  - the turn's change set, which feeds the Diff pane's Keep and Undo and Rewind;
  - refusals for encrypted files, `.git` and `.editora`, and for anything outside the session folder.

  In v2, agents write to disk themselves, and the client sees an edit only as a `tool_call_update` with a diff.
- **Editora already runs one agent that works this way.** The Claude Code CLI behind Editora's own adapter writes
  to disk itself. A `PreToolUse` hook gives Editora the file before each write
  ([`ClaudeCodeAgent.java:64`](../src/main/java/com/editora/claudecli/ClaudeCodeAgent.java),
  [`AgentSession.beforeClaudeWrite`](../src/main/java/com/editora/ui/AgentSession.java)). ACP v2 has no such hook,
  so the plan rebuilds the before-write copy from what the protocol does send:
  - the paths in pending tool calls and permission requests;
  - the diff patch when the edit completes;
  - in a worktree session, a Git snapshot taken when the turn starts.

  Unsaved buffer text reaches the agent through Editora's MCP server, which is the route v2 intends.
- **The rest is mechanical:**
  - the turn ends on `state_update` instead of the `session/prompt` reply;
  - `set_mode` becomes config options;
  - `session/load` becomes `session/resume` with `replayFrom`;
  - `tool_call` becomes `tool_call_update`;
  - diffs become `changes` plus a Git patch;
  - permission requests get a `title` and a `subject`;
  - cancel no longer answers open permission cards;
  - plus some renames.
- **Recommendation.** Start now with V0 (find out which agents rely on `fs/*`) and V1 (work that helps v1 agents
  today and is needed for v2 anyway). Build the dual-version client (V2) behind a setting that is off by default.
  Turn it on by default only when v2 leaves Preview, or when an agent Editora runs drops v1.

## Who is affected

| Agent (registry id) | How it runs | Uses client `fs/*` today | v2 impact |
|---|---|---|---|
| Claude Code CLI (`claude-cli`) | In process, Editora's adapter over `claude` stream-json | No: the CLI writes, with a `PreToolUse` hook | None forced. Editora owns both sides, so it moves to v2 when the client does (V3) |
| Editora Agent (`editora`) | In process ([`EditoraAgent`](../src/main/java/com/editora/harness/EditoraAgent.java)) | Yes, at lines 1014 and 1045 | Editora owns both sides. A private extension keeps every guard (D7) |
| Claude Code ACP (`claude`, `claude-code-acp`), Gemini, Copilot, Codex (`codex-acp`), Qwen, OpenCode, LM Studio preset | External process | Unknown per agent: **V0 measures it** | Lose the buffer path when they move to v2 |
| AI actions ([`CodexAiClient`](../src/main/java/com/editora/ai/CodexAiClient.java)) | External process, separate session | Serves `readTextFile` and `writeTextFile` | Same as the external agents |

Shell edits are already a gap today. An agent that edits through its own shell (`sed -i`, a formatter, a code
generator) bypasses `fs/write_text_file` even on v1. Only the Claude Code CLI path catches them, through its hook on
Bash. The V1 before-write layer covers them for every agent.

## What v2 changes, and where Editora meets it

| Area | Editora today (v1) | v2 | Work |
|---|---|---|---|
| Version | `PROTOCOL_VERSION = 1` ([`AcpJson.java:22`](../src/main/java/com/editora/agent/AcpJson.java)) | Integer `2`. The agent picks the highest version at or below the request. `-32022` with `supported` when none fits | Per-connection version and fallback (§1) |
| `initialize` | `clientCapabilities.fs`, `subagents` opt-in (`AcpJson.java:84`), no client info | `capabilities` and `info` (required); no `fs` or `terminal`; `elicitation.form`/`url`; `auth.terminal`; subagents always on | New builder |
| Files | Serves `fs/read_text_file` and `fs/write_text_file` (`AcpClient.java:640–658`) | Removed. The client offers MCP servers instead | §2 |
| Terminals | Answers `terminal/*` with "Method not supported" | Agent-owned and display-only: `terminal` content, `terminal_update`, `terminal_output_chunk` (base64), `terminal/cancel` | Read-only terminal view (D8) |
| Turn end | `session/prompt` reply carries `stopReason` (`AcpClient.java:401`, `AgentSession.send`) | Reply carries only `messageId`, which means "inserted". The turn ends on `state_update` `idle` with `stopReason` | §3 |
| Prompt while busy | Editora queues it. The Claude CLI steers through `_editora/session/steer` | The agent accepts it in any state and inserts or holds it. `idempotencyKey` for retries | Send now becomes a plain `session/prompt` (G4 for every agent) |
| Cancel | `session/cancel`; open permission cards answered `cancelled` | The agent cancels each open request with `$/cancel_request`, and the client waits for it | Handle `$/cancel_request` (§4) |
| Permission | `toolCall` in the request | `title` (required), `description`, `subject` (`tool_call` or `command` with `command` and `cwd`) | Parser; command cards read `subject.command` |
| Resume | `session/load` when `loadSession`, else `session/resume` (`AcpClient.java:216`, `:344`) | `session/load` and `loadSession` removed; `session/resume` with `replayFrom: {type: start}`, ending in `replay_complete`. Must resend `cwd`, `additionalDirectories` and `mcpServers` | §5 |
| Modes, model, effort | `set_mode` (`:474`), `set_model` (`:464`), `set_config_option` (`:496`), `modes` in the reply (`AcpJson.java:795`) | `set_mode` and `modes` removed. Everything is a config option: categories `mode`, `model`, `model_config`, `speed`, `thought_level`. `configId`, `type: id/boolean` | §6 (G10 for every agent) |
| Tool calls | `tool_call` then `tool_call_update` (`AcpJson.java:713`, `:722`) | `tool_call` removed: the first `tool_call_update` creates the call; `tool_call_content_chunk`; `paused` status; `tool_call/cancel` | Parser |
| Diffs | `oldText`/`newText` (`AcpJson.java:916`) | `changes[]` with `operation` (`add`/`delete`/`modify`/`move`/`copy`), `path`, `oldPath`, an optional `patch` (`git_patch`). The client must cope with no patch | Patch parser; the card works without one |
| Plan | `plan` (`AcpJson.java:737`) | `plan_update` keyed by `planId`, replaces the whole plan, Markdown; `plan_removed` | Plan pane |
| Messages | Chunks; message ids only from the Claude CLI (`_editora_message`) | Chunks need a `messageId`; whole `user_message`, `agent_message` and `agent_thought` | Copy, Edit and Rewind work for every agent |
| Other updates | `current_mode_update` (`AcpJson.java:738`) | Removed (use `config_option_update`). New: `notice`, `compaction_update`/`compaction_summary_chunk`, `session_message`, `session_info_update` | Cards or status line |
| Sessions | None | `session/list` and `session/close` (required with `session`), `session/delete` optional | Close on archive and idle release; import from list |
| MCP servers | `name`, `command`, `args`, `env` map ([`AgentOpsHost.java:43`](../src/main/java/com/editora/ui/AgentOpsHost.java)) | `type` (`stdio`/`http`, which the agent must advertise), absolute `command`, `env` as `[{name, value}]`; no SSE | Builder; header says when an agent takes no stdio MCP |
| Auth | Not used | `auth/login` with `methodId`; terminal auth is launched by the client | Optional: run the login command in the Terminal pane |
| Elicitation | Not handled | `elicitation/create`, form and URL modes (already stable in v1 since 2026-07-22) | Question card (G2 for every agent): V1 |

## Design

### 1. One client, two versions

`AcpClient` gets a per-connection `version` field. Version-specific code stays at the edge, in `AcpJson`'s builders
and parsers. They produce the same internal `Update` records the UI reads today, so the transcript, panes and
catalog do not need to know which version is in use.

- With v2 on for an agent (D2), `initialize` asks for 2.
- If the reply picks 1, Editora sends a v1 `initialize` on the same connection. The spec allows repeating
  `initialize` before any other request. If that fails, Editora restarts the process with v1 (D3).
- `-32022` means the same fallback.
- The version an agent answered is remembered per command and version string, so later starts skip the probe.
- Each connection speaks exactly one version. v2 has no batches and no `null` ids, which Editora does not use anyway.

### 2. Agent edits with no `fs/*`

Each guarantee Editora gives today, and how it holds in v2:

| Guarantee | v1 (today) | v2 |
|---|---|---|
| Copy before the write: Local History and the turn's change set | `writeTextFile` and `beforeAgentWrite` | The layers below, in order |
| Edit lands in the open buffer, undoable, unsaved | `applyToOpenBuffer` | Lost for external agents. The file changes on disk, and the normal external-change path reloads an unmodified buffer. Keep and Undo in the Diff pane replace "the user saves" (as for CLI chats today) |
| Agent sees unsaved text | `readTextFile` serves the buffer | Through Editora's MCP server (`read_buffer`, `edit_buffer`), which chats are already offered and nudged toward (#2275). A dirty file in the folder gets a composer warning (D5) |
| Stale-read refusal | `served.check` | Gone for disk writes. A write over a dirty buffer goes to the existing conflict path |
| Refusals: encrypted, `.git`, `.editora`, outside the folder | Thrown in `writeTextFile` / `AcpFsGuard` | Rejected on the permission card when asked. When not asked (Auto), detected afterwards, with a card offering Undo (D6) |
| Live Collab attribution | `BufferCollab.byAgent` | Arrives as a reload with no agent name. Accepted loss |

The before-write layers, first match wins:

1. **Permission time.** A `session/request_permission` whose `subject` is an edit tool call names its paths before
   the tool runs. Editora copies each file not yet copied this turn.
2. **Pending tool call.** A `tool_call_update` with kind `edit`, `delete` or `move` and status `pending` or
   `in_progress` names paths in `content[].changes[]` (`path`, `oldPath`) or `locations[]`. Same copy. Agents usually
   send this before running the tool, but nothing requires it, so this layer can race the write.
3. **Reverse patch.** When an edit completes with a `git_patch` and its file was not copied, the patch applied in
   reverse to the current file gives the text before.
4. **Turn baseline (worktree sessions, D4).** When a turn starts, Editora snapshots the worktree into a tree object:
   a copy of the index as `GIT_INDEX_FILE`, then `git add -A` and `git write-tree`. Shell edits, and files the other
   layers missed, take their before text from that tree. The stat cache makes this cheap on a clean tree. V1
   measures it on Editora's own repository and on a large one, per the per-change performance rule.
5. **Nothing.** The change is marked "before unknown", and the Diff pane compares it with `HEAD`.

Layers 2–4 also help v1 today: shell edits by agents other than the Claude CLI are not in any change set now. That is
why the layer ships in V1, before any v2 code.

### 3. Turn lifecycle

- `AcpClient.prompt` returns two things: insertion (the `messageId`) and the turn's end. The turn ends when a
  `state_update` of `idle` arrives with its `stopReason`. Callers keep one `CompletableFuture<String>` that
  completes with the stop reason, so `AgentSession.send` does not change.
- The client must recognise `idle` even with no `stopReason`, and must not treat the prompt's reply as the end of the
  turn.
- `idle` with `stopReason: error` and `error` set marks the turn failed and shows the message.
- `requires_action` feeds Needs you.
- `background` (terminals, tool calls, subagents still running) shows on the session row and in the Running
  section. An omitted list means "not reported", not "nothing running".
- **Send while busy:**
  - the queued row stays Editora's;
  - Send now becomes a plain `session/prompt` mid-turn;
  - `idempotencyKey` is the message's uuid, so a retry after a dropped pipe is not inserted twice;
  - the Claude CLI's `_editora/session/steer` stays until V3.

### 4. Cancel and permissions

- `session/cancel` no longer answers open permission cards. Each card closes when its `$/cancel_request` arrives. If
  the agent goes `idle` and cards are still open, Editora closes them then.
- A permission card reads `title` and `description`. A `command` subject shows the command and its `cwd`, and
  `PermissionScopes.commandPrefix` works on `subject.command` instead of a parsed title.
- A card for a tool call that advertises `capabilities.cancel` gets Stop (`tool_call/cancel`). A terminal with
  that capability gets Stop too (`terminal/cancel`).

### 5. Sessions

- **Resume.** Open uses `session/resume` with `replayFrom: {type: start}` when the transcript is not cached, and no
  `replayFrom` (attach only) when it is. A replay is complete only after `replay_complete`. `cwd`,
  `additionalDirectories` and `mcpServers` are always sent again.
- **Close.** Archive and idle release send `session/close`, and `-32002` counts as closed.
- **List.** `session/list` can later fill an "Import the agent's sessions" action (round 2, considered but not
  ranked).
- **MCP servers.** Editora's server is sent as `type: stdio`, and only when the agent advertises `session.mcp.stdio`.
  When it does not, the session header says that this agent gets no Editora tools.
  V2 checks that `McpConnectCommand.relayCommand` always gives an absolute program path (v2 refuses a relative one). The chat token moves into the `env` list.

### 6. Modes, model, effort

Everything goes through `session/set_config_option` (`configId`, `type`, `value`), and each answer replaces the
whole list:

- the mode chip reads the `mode` category;
- the model chip reads `model`;
- the effort chip reads `thought_level`;
- `speed` gets a chip only when an agent offers it.

Unknown categories show nowhere but do no harm. On v1, Editora already prefers config options when an agent offers
them, so V1 can drop `set_mode` and `set_model` for those agents now.

### 7. Transcript

- A tool card is created on its first `tool_call_update`.
- Chunks and whole messages are keyed by type and `messageId`. That gives Copy, Edit and Rewind to every agent, not
  only the Claude CLI.
- Diff cards parse `git_patch` with the Git subsystem's patch reader. A change with no patch shows its operation and
  path, and opens the before copy against the disk.
- `terminal` content draws as a read-only terminal (the Termina-based emulator), sized from `size`. Output snapshots
  replace the screen, and each chunk is decoded on its own. Opening one shows it in the Terminal pane, read-only
  (D8).
- `plan_update` replaces the Plan pane's plan with that `planId`, and `plan_removed` clears it.
- `notice` becomes a quiet transcript row. `compaction_update` becomes a "Context compacted" row with its summary.
  `session_info_update` renames the session.

### 8. Editora's own agents (V3)

- **Editora Agent.** Its file tools keep every guard through a private extension, `_editora/fs/read_text_file` and
  `_editora/fs/write_text_file`, which `AcpClient` serves only to in-process agents (D7). V0 checks that v2 still
  allows `_`-prefixed extension methods: the extensibility page has not been read yet.
- **Claude Code CLI adapter.** It moves to v2's shapes:
  - `state_update` at turn end;
  - mid-turn `session/prompt` instead of `_editora/session/steer`;
  - config options only;
  - `user_message` and `agent_message` instead of `_editora_message`.

  Rewind stays an extension.
- **`FakeAcpAgent`.** It gets a v2 mode in V0, so every later step has tests that fail before and pass after.

## Milestones

| Step | What | Size | Ships |
|---|---|---|---|
| **V0 Inventory** | Run each registry agent at its latest version through a logging transport and record: does it call `fs/*`, does it answer `protocolVersion: 2`, does it offer config options, elicitation, `session.mcp.stdio`. Read `schema/v2/schema.json` and the unread pages (extensibility, config options, transports) for the open points below. `FakeAcpAgent` v2 mode. Result table added to this doc | S | Docs and test code only |
| **V1 Works on v1 too** | Before-write layers 1–4 (with the turn-baseline A/B); `$/cancel_request`; elicitation question card (G2); config options as the only mode, model and effort path where offered (G10); `plan_update` | M | Next release |
| **V2 Dual-version client** | §1 version handling; v2 builders and parsers at the `AcpJson` edge; §3 turn lifecycle; §4; §5; diff patches; read-only terminals; setting `agentAcpV2` (off by default, per-agent override; settings migration keeps users' choices); every `AcpClient*` test run on both versions | L | Behind the setting |
| **V3 Own agents on v2** | Editora Agent with the `_editora/fs/*` extension; the Claude CLI adapter on v2 shapes; v1 code kept for external agents | M | Behind the setting |
| **V4 Default on** | Flip the default when v2 leaves Preview, or sooner for an agent that drops v1 | S | Release after that |

Performance: V1 measures the turn-baseline cost (turn start, A/B on and off). V2 runs the transcript streaming A/B
with a v2 fake agent against v1, per [performance.md](performance.md#per-change-check).

## Open points (V0 answers them)

- Where `usage` goes in v2: the migration guide puts it on the `idle` `state_update`, while the prompt-lifecycle page
  sends it through `usage_update`. The schema decides.
- Whether v2 keeps `_`-prefixed extension methods and `_meta` as in v1.
- Whether any agent or adapter already speaks v2. None of the pages read says.
- Whether a v1 agent accepts a second `initialize` (D3's fallback).

## Decisions for adl

| # | Question | Recommendation |
|---|---|---|
| D1 | When to start | V0 and V1 now: they help v1 agents and are needed anyway. V2 after V1 lands. V4 waits for v2 stable |
| D2 | v2 on by default while it is Preview? | No. Setting `agentAcpV2` off, with a per-agent override for trying it |
| D3 | An agent answers v1 to a v2 request | Send a v1 `initialize` on the same connection, restart only if that fails, and remember the answer per agent version |
| D4 | Git turn baseline | Yes, in worktree sessions only, if its A/B stays within the performance rule. Folder sessions rely on layers 1–3 and Local History |
| D5 | Unsaved buffers in a v2 session | A composer warning naming the unsaved files in the session folder ("the agent reads the saved text"), plus Editora's tools offered. Never refuse to send |
| D6 | v2 agent writes a protected path (encrypted, `.git`, `.editora`, outside the folder) | Reject on the permission card automatically. When no card was asked, a transcript card with Undo from the before copy. Never restore silently |
| D7 | Editora Agent's file access in v2 | Private `_editora/fs/*` extension, which keeps every guard. Alternative: tools call the host directly, which is more code and makes two paths |
| D8 | Display-only terminals | A read-only terminal in the tool card that opens in the Terminal pane. Not a plain text block: the output is a terminal screen with escape sequences |

## Sources

Read 2026-12-13:
[v2 migration](https://agentclientprotocol.com/protocol/v2/migration),
[v2 overview](https://agentclientprotocol.com/protocol/v2/overview),
[initialization](https://agentclientprotocol.com/protocol/v2/initialization),
[session setup](https://agentclientprotocol.com/protocol/v2/session-setup),
[prompt lifecycle](https://agentclientprotocol.com/protocol/v2/prompt-lifecycle),
[tool calls](https://agentclientprotocol.com/protocol/v2/tool-calls),
[updates](https://agentclientprotocol.com/updates).

Parts of the migration and prompt-lifecycle pages came back as summaries rather than verbatim text: the migration
page's tail, and the prompt-lifecycle page from "Retrying a prompt" on (cancellation, failures, compaction). V0
re-reads them against the schema. Editora facts come from `origin/master` at `8784d50fa`.
