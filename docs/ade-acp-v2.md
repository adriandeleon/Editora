# ACP v2 in Editora: migration plan

As of 2026-12-13, at `8784d50fa` (master, with the ADE merged in #2392). This is a plan. adl accepted
decisions D1–D8 (at the end) as recommended on 2026-12-13, and V0's results are in [V0 inventory](#v0-inventory). It follows idea 4 of
[UX comparison round 2](ade-ux-comparison-round2-2026-12-12.md#acp-where-the-protocol-is-going-and-what-editoras-client-handles).

## Summary

- **Nothing breaks yet.** ACP v2 has been in Preview since 2026-11-20. It is opt-in and not frozen. No date is given
  for it to become stable, and none for v1 to end. The migration guide expects v1-only agents and clients to "remain
  common for some time", and it recommends supporting both. Editora breaks only when an agent it runs stops speaking
  v1.
- **What matters to Editora is that the client's `fs/*` methods are gone.** Editora serves `fs/read_text_file` and
  `fs/write_text_file`, but no `terminal/*` method. (Round 2 said Editora serves both, which was wrong: see
  [`AcpClient.java:640`](../src/main/java/com/editora/agent/AcpClient.java).) An edit that comes through those
  two methods gets the following today:
  - the unsaved text of an open buffer;
  - the edit applied to that buffer as one undoable change, which the user then saves;
  - a refusal when the buffer changed since the agent read it;
  - a Local History copy before a closed file is written;
  - the turn's change set, which feeds the Diff pane's Keep and Undo and Rewind;
  - refusals for encrypted files, `.git` and `.editora`, and for anything outside the session folder.

  In v2, agents write to disk themselves, and the client sees an edit only as a `tool_call_update` with a diff.
- **V0 found that this gap is already here, on v1.** Of the six external agents' current releases, only Gemini and
  Qwen send edits through `fs/*`, and both fall back to the disk without it. Claude Code ACP, Codex and OpenCode
  already write to disk themselves, so their edits get none of the protections above today. The before-write layer is
  needed now, whatever happens to v2. Two of the agents (Claude Code ACP, Codex) already answer v2. Editora's default
  `claude-code-acp` command names a deprecated package. See [V0 inventory](#v0-inventory).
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
- **Recommendation.** V0 is done. Start V1 now (work that helps v1 agents today and is needed for v2 anyway), with
  the before-write layer first. Build the dual-version client (V2) behind a setting that is off by default.
  Turn it on by default only when v2 leaves Preview, or when an agent Editora runs drops v1.

## Who is affected

| Agent (registry id) | How it runs | Uses client `fs/*` today | v2 impact |
|---|---|---|---|
| Claude Code CLI (`claude-cli`) | In process, Editora's adapter over `claude` stream-json | No: the CLI writes, with a `PreToolUse` hook | None forced. Editora owns both sides, so it moves to v2 when the client does (V3) |
| Editora Agent (`editora`) | In process ([`EditoraAgent`](../src/main/java/com/editora/harness/EditoraAgent.java)) | Yes, at lines 1014 and 1045 | Editora owns both sides. A private extension keeps every guard (D7) |
| Gemini (`gemini`), Qwen (`qwen`) | External process | Yes, when the client advertises `fs`; to disk without it | Lose the buffer path; neither speaks v2 yet |
| Claude Code ACP (`claude`), Codex (`codex`), OpenCode (`opencode`, LM Studio preset) | External process | No: they write to disk themselves already (V0) | None for files: the gap is already here. Claude Code ACP and Codex answer v2 |
| Copilot (`copilot`) | External process | Unknown: closed source | Unknown |
| AI actions ([`CodexAiClient`](../src/main/java/com/editora/ai/CodexAiClient.java)) | External process, separate session | Serves `readTextFile` and `writeTextFile` | Same as the external agents |

Disk edits are already a gap today. Claude Code ACP, Codex and OpenCode write files with their own tools, and any
agent can edit through its shell (`sed -i`, a formatter, a code generator). Neither path goes through
`fs/write_text_file`. Only the Claude Code CLI path catches them, through its hook. The V1 before-write layer covers
them for every agent.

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
- **`FakeAcpAgent`.** It gets a v2 mode in V2, where its first user is, so every later step has tests that fail
  before and pass after. V2 also tests against the real agents that answer v2 (Claude Code ACP, Codex).

## Milestones

| Step | What | Size | Ships |
|---|---|---|---|
| **V0 Inventory** | Done 2026-12-13: [V0 inventory](#v0-inventory). The agents' sources read at their latest tags, a handshake probe (`scripts/probes/AcpProbe.java`), and the schema's open points answered. The `FakeAcpAgent` v2 mode moved to V2 | S | This PR |
| **V1 Works on v1 too** | Before-write layers 1–4 (with the turn-baseline A/B), first: in [#2399](https://github.com/adriandeleon/Editora/pull/2399), with the baseline at 17 ms per prompt and about 25 ms at turn end on a 9,262-file worktree; the Claude Code ACP default command becomes `claude-agent-acp`: in [#2401](https://github.com/adriandeleon/Editora/pull/2401), the old one still runs when it is all there is; `$/cancel_request`: in [#2407](https://github.com/adriandeleon/Editora/pull/2407); elicitation question card (G2): form mode in [#2415](https://github.com/adriandeleon/Editora/pull/2415), URL mode later; config options as the only mode, model and effort path where offered (G10): in [#2417](https://github.com/adriandeleon/Editora/pull/2417), which keeps the session's whole state across config answers; `plan_update` and `plan_removed`: in [#2432](https://github.com/adriandeleon/Editora/pull/2432), Markdown plans as one card rewritten in place | M | Next release |
| **V2 Dual-version client** | `FakeAcpAgent` v2 mode; §1 version handling; v2 builders and parsers at the `AcpJson` edge; §3 turn lifecycle; §4; §5; diff patches; read-only terminals; setting `agentAcpV2` (off by default, per-agent override; settings migration keeps users' choices); every `AcpClient*` test run on both versions | L | Behind the setting |
| **V3 Own agents on v2** | Editora Agent with the `_editora/fs/*` extension; the Claude CLI adapter on v2 shapes; v1 code kept for external agents | M | Behind the setting |
| **V4 Default on** | Flip the default when v2 leaves Preview, or sooner for an agent that drops v1 | S | Release after that |

Performance: V1 measures the turn-baseline cost (turn start, A/B on and off). V2 runs the transcript streaming A/B
with a v2 fake agent against v1, per [performance.md](performance.md#per-change-check).

## V0 inventory

Done 2026-12-13, by two methods:

- **Source reads.** Each agent's latest release was read from source at a tag.
- **Handshake probe.** [`scripts/probes/AcpProbe.java`](../scripts/probes/AcpProbe.java) asks for v2, then v1, then
  opens a session in a scratch folder. It sends no prompt, so nothing is billed. It ran against the two agents
  installed here: codex-acp 1.12.0 and OpenCode 2.4.5. Gemini, Qwen, Claude Code ACP and the Copilot CLI are not
  installed here and were not downloaded.

### Agents

| Agent (Editora's command) | Latest release | Client `fs/*` | `terminal/*` | v2 | Config options | Elicitation | Resume, list |
|---|---|---|---|---|---|---|---|
| Claude Code ACP (`claude-code-acp`, now `claude-agent-acp`) | 0.117.1, 2026-12-11 | Never: Claude's own tools write. The deprecated 0.16.2 uses `fs/*` and `terminal/create` when the client advertises them | Never; output is display-only | Yes: SDK router, `CLAUDE_AGENT_ACP_PROTOCOL` = `auto` | Yes (mode, model, effort, fast, …), plus legacy `modes` | Form and URL, when advertised. Without form support, AskUserQuestion is off | Yes |
| Codex (`codex-acp`, now `@agentclientprotocol/codex-acp`, TypeScript) | 2.14.1, 2026-12-12 | Never | Never; output is display-only | Yes: SDK router. The installed 1.12.0 answered 1 | Yes, plus `modes` and `models` | Form and URL, when advertised | Yes |
| OpenCode (`opencode acp`) | 2.5.1, 2026-12-09 | Never | Never | No: hard-coded 1 | Yes; `set_mode` is an alias | Form, when advertised | Yes |
| Gemini CLI (`gemini --acp`) | 0.73.0, 2026-12-08 | When advertised, per flag; to disk outside the cwd, under `~/.gemini`, or without the flag | No | No (SDK 0.16.1) | No: `modes` and `set_model` | No | `session/load` only |
| Qwen Code (`qwen --acp`) | 0.30.0, 2026-12-13 | When advertised, per flag; to disk without it | No | No (SDK 0.14.1) | Yes, plus `modes` and `set_model` | No | Yes |
| Copilot CLI (`copilot --acp`) | 1.0.125, 2026-12-11 | Unknown: closed source, binary not downloaded | Unknown | Unknown | Yes (changelog) | Form questions, by its changelog (1.0.115) | Load (changelog) |

Sources, at these tags:

- [claude-agent-acp v0.117.1](https://github.com/agentclientprotocol/claude-agent-acp/tree/b8e62260816aa7dcc0840cc4b2cd2dedc758bb78);
  its CHANGELOG 0.18.0 records the switch to Claude's own tools.
- [claude-code-acp v0.16.2](https://github.com/agentclientprotocol/claude-agent-acp/tree/e5b836820bcc1350699d53c488bd1a1a7223d86c)
  (`src/acp-agent.ts` lines 1138–1148).
- [codex-acp v2.14.1](https://github.com/agentclientprotocol/codex-acp/tree/56c0e719d02c86999245c9c1a7ebff36a926ad47);
  the Rust `zed-industries/codex-acp` is archived after v0.16.0.
- [opencode v2.5.1](https://github.com/anomalyco/opencode/tree/d98c6c183c72d0f9aa66108721b2a27c04936df2).
- [gemini-cli v0.73.0](https://github.com/google-gemini/gemini-cli/tree/749d4f22852febf6f7e56cc5005ec052b6faffb2)
  (`packages/cli/src/acp/acpFileSystemService.ts`).
- [qwen-code v0.30.0](https://github.com/QwenLM/qwen-code/tree/3f562bcce7ecc95052c95df5db58cab09c91e7fb)
  (`packages/cli/src/acp-integration/service/filesystem.ts`).
- The Copilot CLI [changelog](https://github.com/github/copilot-cli/blob/10bd9d3b484fb6b27ebe403952f59c9510c288c2/changelog.md).

### What it changes in the plan

1. **The v2 removal of `fs/*` costs little.** Only Gemini and Qwen use it, and both fall back to the disk.
2. **The gap is already here.** Claude Code ACP, Codex and OpenCode already write to disk themselves on v1. Their
   edits get no buffer path, no stale-read refusal, and no Local History copy or change-set entry through `fs/*`.
   That makes the before-write layer (§2) the first V1 item, whatever happens to v2.
3. **Editora's default Claude Code ACP command is deprecated.** The registry launches `claude-code-acp`, a deprecated
   package last released as 0.16.2. A user who still has it gets the old client-`fs` behaviour, and never gets
   updates. V1 makes `claude-agent-acp` the default. A user's own override is kept, and when only the old binary is
   on the `PATH`, a hint names the new one.
4. **v2 agents exist now.** Claude Code ACP 0.117.1 and Codex 2.14.1 serve v1 and v2 through the SDK's router. V2
   can be tested against real agents, not only the fake.
5. **Config options are close to universal.** Every agent but Gemini offers them, so V1's G10 path covers most
   agents. Gemini keeps the v1 `set_mode` and `set_model` path, which v1 still allows.
6. **Elicitation lights up three agents at once.** Claude Code ACP, Codex and OpenCode send `elicitation/create` as
   soon as the client advertises form support. Claude Code ACP turns AskUserQuestion off without it, so Editora
   users of that agent get no question cards today. The V1 G2 card fixes that.
7. **D3, tested.** codex-acp 1.12.0 answers a second `initialize` with `-32603` "Already initialized". OpenCode
   2.4.5 answers it. So the restart path is needed, and remembering each agent version's answer makes the restart a
   one-time cost.

### Spec points answered

- **Usage.** In the stable v2 schema, usage goes only through `usage_update` (`used`, `size`, `cost`). The idle
  `state_update` has `stopReason`, `background` and `_meta`, and no `usage`. The migration guide's `usage` on
  `state_update` is in the unstable schema only.
- **Extensions.** `_`-prefixed methods and `_meta` are unchanged from v1. An unknown `_` request gets `-32601`, and
  extensions should advertise themselves under namespaced `_meta` keys. D7's `_editora/fs/*` holds.
- **Transport.** stdio framing is unchanged: one JSON-RPC object per line. The client ends a connection by closing
  the agent's stdin.
- **Repeated `initialize`.** v2 allows it before any other request (`-32600` after one). The v1 spec does not say,
  and agents differ (point 7).
- **SDK routers.** TypeScript `agentProtocolRouter().withV1().withV2()` and Rust `protocol_router()` pick an
  implementation per connection and do not translate. This is how Claude Code ACP and Codex serve both versions.

### Still unknown

The Copilot CLI's file and terminal behaviour. Finding out means downloading its platform package (about 250 MB) and
inspecting it, or running a prompt with it.

## Decisions

adl accepted all eight as recommended on 2026-12-13.

| # | Question | Decision |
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
