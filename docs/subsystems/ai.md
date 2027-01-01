# AI providers and agents

AI actions use `AiCoordinator` → `AiService` → `AiClient`; the agent panel uses
`AgentCoordinator` → `AcpClient` over stdio. Both remain behind the master AI switch,
but their individual enable flags are independent.

`AcpClient` reaches its agent through an `AcpTransport`: `ProcessAcpTransport` spawns an external agent
and speaks over its stdio; `InProcessAcpTransport` runs an agent inside the editor on a daemon thread, over two
in-memory `BytePipe`s. Everything above the transport (the JSON-RPC loop, `AcpFsGuard`, the panel) is the same
for both. `FakeAcpAgent` runs either way, so the tests check the two transports against each other.

Beyond `fs/*` and `session/request_permission`, `AcpClient` answers `elicitation/create` in form mode: the form is
asked as a question request and shown on the question card (`AcpElicitation`, see
[ade-transcript.md](../ade-transcript.md#questions)). `CodexAiClient`, which has no card, answers every request with
nothing, so a form there is cancelled.

AI Actions supports Anthropic Messages, OpenAI-compatible chat completions, the dedicated
LM Studio / Bionic provider, Codex, the Claude Code CLI (`AiProvider.CLAUDE_CLI`), and `AiProvider.AGENT`: the Editora Agent's provider, endpoint, model and
key (`Settings.get*For(AGENT)` resolve them through `ai.AgentProviders`; the `set*For(AGENT)` calls do nothing,
so the AI Actions page cannot change the agent's settings). All palette actions resolve through
`WindowCommandRegistrar`.

Successful `explanation.md` buffers end with a localized agent/model footer. `AiClient` extracts
model metadata from OpenAI-compatible chunks (including LM Studio) or Anthropic `message_start`;
`AiService` forwards it through its FX-thread generation guard. The explanation captures the provider
and requested model at launch, then prefers the response model. Missing metadata falls back to the
requested model, or explicitly shows Unknown if both are absent. This identifies the direct AI
Actions provider; the independently selected ACP chat agent does not generate these explanations.

## Editora Agent

Editora's own agent (`com.editora.harness`), planned in `docs/agent-harness-plan.md`. It is the `editora`
row of `AcpAgentRegistry` (`inProcess()`): `AgentCoordinator.spawnClient` builds an `AgentConfig` from
Settings on the FX thread and opens `EditoraAgent.server(config)` over an `InProcessAcpTransport`, so the
panel, `AcpFsGuard`, permissions and change sets are the ones every agent uses.

- `EditoraAgent` answers `initialize`, `session/new`, `session/prompt`, `session/cancel` and the model
  selector (`configOptions`, category `model`). Turns run one at a time on its own thread; a cancel stops
  the request in flight through `ModelClient.Turn`. `session/resume` and `session/load` reopen a saved chat
  (below).
- `ModelClient` streams OpenAI-compatible chat completions (JDK `HttpClient`, `SseParser`), with an idle
  watchdog and the cleartext-key refusal. `ChatStream` reads text, reasoning (`reasoning_content` or
  `reasoning`), finish reason and usage; reasoning is shown as thoughts and never sent back.
- `SystemPrompt` is built once per chat and stays byte-identical, so the provider's prompt cache serves it.
  `EditorState` (captured through the window's `McpBridge` at each prompt) goes in front of the user's text
  instead; the coordinator's own context header is skipped for this agent.
- Cost: `Usage.cost` prefers the provider's `usage.cost`, else `AgentProviders` list prices (verify them
  when they change). The agent sends a `usage_update` after each request; `AcpClient` routes it to
  `Host.onUsage` and the panel's usage label. The per-chat cap is checked before each request.
- Settings: `agentProvider`, `agentEndpoint`, `agentModel`, `agentCostCapUsd` (schema 202); the key is the
  vault's `KeySlot.AGENT` (`ai-api-key.agent`), never an AI Actions provider's.
- Tools (milestone 3, read-only): `ReadTools` behind `ToolRegistry`, which turns every model mistake (unknown
  name, arguments that are not JSON or do not fit the schema, a failing tool) into an answer, and caps each at
  20,000 characters. Lookups take the line and the symbol as written (the column is found on the line).
  File reads go to the client as `fs/read_text_file` (so `AcpFsGuard` and live buffer text apply); language-server
  lookups call `McpBridge.openForLanguageServer`, which opens a background tab (`WindowMcpBridge`) closed by
  `releaseLanguageServerFiles` when the turn ends. A turn is a loop of at most `AgentConfig.maxSteps` (40)
  requests; the same failing call three times stops it. Tool calls in a turn keep their reasoning for DeepSeek's
  thinking mode; the history keeps none.
- Edits (milestone 4): `EditTools` (`edit_file`, `write_file`, `rename_symbol`). Writes go to the client as
  `fs/write_text_file`, so `AgentCoordinator`'s write rules apply (undoable buffer edit, Local History copy,
  `ServedText` stale-write refusal, `AgentChangeSets`). `rename_symbol` calls `McpBridge.renameSymbol`
  (`previewRename` then the workspace-edit path, undone by Undo Last Refactoring). After an edit the tool waits up
  to 3 s for the file's next diagnostics publish (`LspCoordinator.diagnosticsVersion`) and returns its errors and
  warnings. Modes are the `mode` select of `configOptions`: Edit, Ask (`session/request_permission`, with "allow
  for this chat") and Plan (edit tools are not offered, and refused if called). Code actions and the formatter are
  not tools yet.
- Run and test (milestone 5): `RunTools` (`run_shell`, `run_tests`, `test_results`), kind `execute` except
  `test_results`, so Plan mode leaves them out. Both runners ask through `Tool.Context.allowAction`; the
  "allow for this chat" key of a shell command is its program plus a plain subcommand (`RunTools.permissionKey`,
  which is `PermissionScopes.commandKey`), or its whole text when it has no safe prefix. `run_shell` names the
  command in its request's `rawInput`, so the card offers the scope menu ("Permissions" below). `Tool.Context.saveEdits` saves the open
  buffers the chat wrote (`Session.unsaved`) before either runs. `run_shell` uses `bash -c` (else `sh -c`;
  `cmd /c` on Windows) in the chat folder, input closed, `TERM=dumb` and pagers off, a timeout (120 s default,
  600 s at most), output kept as its first 4,000 and last 16,000 characters; Stop or the timeout kills the
  process tree. For a remote or mapped folder it runs on `ExecTargets.forPath(folder)` (the SSH host, WSL distribution or container
  that owns it, gated by the remote-commands setting and the host's permission) as `sh -c "exec 2>&1\n<command>"`
  with the same plain-output variables; Stop and the timeout call `RemoteProcess.signalTree(true)` (its process
  group there), a dropped connection is said as such, and a target that cannot run says why. `run_tests` drives the window's own commands
  (`test.runAtCaret`, `test.runClassAtCaret` after `McpBridge.openFile`, or `test.run`), tells its run from the
  last by `McpBridge.lastTestRunStart`, waits for it to end (`test.stop` on Stop or timeout) and answers from
  `McpBridge.testResults`. A file opened this way brings the editor back in the agent layout.
- Debug (milestone 6): `DebugTools` (`debug_test`, `debug_state`, `evaluate`, `debug_step`, `debug_stop`) drive the
  window's debugger. `debug_test` refuses while a session is live, asks (`allowAction`, key `debug`), saves edits,
  sets breakpoints through `McpBridge.setBreakpoint` (`MapDebugFollow.toggleCardBreakpoint`, only when the line
  has none), opens the test at its line and runs `test.debugAtCaret` / `test.debugClassAtCaret`. It waits on two
  stamps from `DebugPanel` (a shared, only-growing sequence): `debugStarts` (a session began) and `debugStops` (a
  stop's call stack arrived), so a run that starts and ends between two looks is still told, and a step's new stop
  is told from the old one. `evaluate` (asks, key `evaluate`) calls `DapManager.evaluate` in the selected frame
  (`repl` context, 10 s). `debug_state` is read-only and stays in Plan mode.
  The calls themselves are `mcp.DebugCalls`, shared with the MCP catalog's `debug_test`, `debug_step`, `evaluate`,
  `debug_stop` and `breakpoints` (`McpTools`), so both answer alike. A bridge with no window (an ADE chat's folder,
  `docs/ade-debugger.md` §2g) debugs through `McpBridge.startDebugTest` / `debugControl` and the folder's
  `FolderDebugger` instead of the window's commands; the debug tools are not in `Tool.NEEDS_WINDOW`. The
  windowless bridge hands its debug calls to an IDE window open on its folder (`WindowManager.windowBridgeOn`),
  unless the chat's own ADE session still lives. `breakpoints` (kind `edit`, so Plan mode leaves it out, no
  question) lists, sets and removes line breakpoints in the shared store.
- Running apps (`docs/ade-apply-changes.md`): `AppTools` (`apply_changes`) and the MCP catalog's tool share
  `mcp.AppCalls`, which picks the app, asks (key `restart=<app>`), restarts it through `McpBridge.restartApp` and waits.
  `ui.AdeAppCalls` answers the bridges; a debugged program takes the edits through `McpBridge.applyToDebugged`.
- Spring Boot (Spring Boot plan, M6): `SpringTools` (`spring_beans`, `spring_mappings`, `spring_live`), kinds
  `search`/`read`, so Plan mode keeps them. They render `McpBridge.springBeans` / `springMappings` / `springLive` as
  text (the MCP tools of the same names answer JSON); a bridge refusal (no Spring Boot project, server off or
  untrusted, no running app) is the tool's failure.
- Answer in the editor (milestone 7): `AnswerTools` (`add_review_comment`, `list_review_comments`,
  `reply_review_comment`, `resolve_review_comment`, `propose_edit`, `show_on_map`), kind `other`/`read`, so Plan mode
  keeps them; the author is "Editora Agent". Review comments go through `McpBridge.addReview` and friends.
  `propose_edit` opens the file then calls `McpBridge.proposeEdit` on a thread of its own, interrupted on Stop (the
  proposal tab closes). `show_on_map` parses `path:start-end | title | note` lines into `McpBridge.MapStop`s;
  `WindowMcpHost.showMapTour` opens the Map window and plays them as an unsaved, read-only trail
  (`ProjectMapTrails.playUnsaved`, name `agent-tour`): no file is written into `.editora/map-trails`.
- Endurance (milestone 8): `Endurance` holds the pure decisions. `ModelClient.ModelException` carries a kind
  (`classify`: 408/409/425/429/529/5xx and network or mid-stream breaks are `TRANSIENT`; a 400/413/422 whose message
  speaks of the context length is `CONTEXT_FULL`) and the `Retry-After` wait. `EditoraAgent.requestWithRetry` sends a
  step up to `MAX_ATTEMPTS` (4) times while nothing of the reply was shown, waiting `waitMillis` (1, 2, 4 s × the
  base, or Retry-After, capped at 30 s; Stop-aware) with a thought saying so. `CONTEXT_FULL` compacts once (forced)
  and resends the step. A `length` finish with no tool calls adds `Endurance.CONTINUE` (at most 2 per turn); an
  empty reply adds `ANSWER_NOW` once. Both start with `NOTE_TAG`, which `shownPrompt` hides from a replay. The same
  call (`callKey`) gets `loopNote` from the third time and stops the turn at the fifth. `EditoraAgentProbeTest`
  (opt-in: `-Deditora.harness.probe=true`, `EDITORA_AGENT_API_KEY`) runs three tasks against a real model with a
  $0.10 cap each and prints requests, tool calls, tokens and cost per task.
- Secrets (`SecretRedactor`, pure): every tool result (in `runTools`, before the panel row and the model
  message), the rendered `EditorState` and the text of attached `resource` blocks (`promptText(blocks,
  redactor)`; typed text is left as the user wrote it) are redacted. Known values (`AgentConfig.secrets`: the AI
  Actions keys from `AgentCoordinator`, plus the agent's own key) and environment values whose names say secret are
  replaced exactly, longest first; then token formats, `scheme://user:password@`, and `name = value` assignments
  whose name says secret and whose value `looksSecret` (not an interpolation, placeholder, call or dotted
  reference). The result gets `SecretRedactor.note`. `Tool.Context.writeFile` refuses content holding a placeholder
  the file did not already hold. Saved chats hold the redacted text.
- Chats between runs: `ChatStore` keeps each chat as `<config>/agent-chats/<id>.json` (owner-only, the newest 40),
  written before a reply's tool calls run and when the turn ends. Reasoning is never kept. On load, `repair`
  answers any call without a recorded result with `ChatStore.INTERRUPTED` (never re-run), and the agent replays
  the chat as `user_message_chunk` / `agent_message_chunk` / `tool_call` updates before it answers; the
  coordinator shows replayed prompts only while a resume is in flight (`replaying`). `AgentConfig.chatsDir`
  null (tests, a host without a config dir) keeps chats in memory only.
- Compaction (`Compaction`): when the last request's prompt tokens reach 75% of the model's window, tool results
  longer than 300 characters before the last two user turns become a one-line stub; when the estimate is still
  above half the window, the turns before those two are summarized by the same model (no tools) and replaced by
  the summary and an acknowledgement. `/compact` (advertised with `available_commands_update`) forces both.
- Attention: `AgentOpsHost.agentActivity` feeds each window's `AgentAttention` (the state it last saw); a change
  to NEEDS_YOU, or to idle from a turn, while neither the window nor the detached chat has the focus posts
  `DesktopNotifier.post` (setting `agentNotify`, on). Tests swap `AgentOpsHost.poster`; surefire sets
  `editora.desktopNotifications=off` so no test reaches the desktop.
- Chats navigation: `agent.nextChat` / `agent.previousChat` → `AgentCoordinator.stepChat` →
  `AgentSessionsSidebar.step`, which moves from the selected row (else the open chat) and opens through the
  column's own `open` action (a worktree chat's window comes forward).
- Step detail: `agent.toggleStepDetail` → `AgentPanel.setStepDetail`, a `detail` flag on every `AgentStepGroup`,
  `AgentToolCard` and `AgentThoughtBlock` that shows them open without touching their own state, and is given to
  new ones as they come.
- Agent layout: `view.agentLayout` (`AgentLayout`, per window, saved as `WorkspaceState.agentLayout`) is a chrome
  overlay like Zen, folded into `WindowChromeCoordinator.applyChromeVisibility` (`agentLayoutActive`): toolbar and
  tool stripes hidden, the AI Agent tool window headerless (`ToolWindowManager.setHeaderShown`). Inside it the chat
  is alone (`chatOnly`: maximized, nothing else open) or has something beside it: `revealEditorBesideAgent`
  (`WindowMcpBridge.Host.revealEditor`, the agent ops' `openPath`, `openPathAt`, `reviewTurn`, `reviewFile`,
  `openCodeTab`) un-maximizes it and sends the Welcome tab away; `openBeside` opens a Workspace link's tool window
  (on the chat's side with `openInSplit`); `backToChat` / `agent.focusChat` closes the rest and maximizes again.
  The chat's window closing (closed, replaced, popped out, Zen) ends the layout (`toolWindowChanged`);
  `applyAgentSupport` → `reconcile` drops a saved layout when the agent is off and opens the chat for one that is
  on. The panel gets `setLayoutState` (heading, back-to-chat button) and reports its status-bar line through
  `setOnLayoutSummary` (`StatusBar.setAgentLayoutLine`). Design: `docs/harness-view-review-2026-12-06.md`.
  CLI: `--agent`, `--prompt`, `--resume` (`App.applyAgentRequest` → `WindowManager.applyAgentLaunch`, which waits
  for the project's window; forwarded launches carry them).
- Tests: `FakeModelServer` (loopback, scripted SSE) drives `ModelClientTest`, `EditoraAgentTest` and
  `EditoraAgentChatsTest` (through `AcpClient`) and the panel test in `AgentCoordinatorSessionFxTest`;
  `RunToolsTest`, `ChatStoreTest`, `CompactionTest`, `AgentLayoutFxTest`, `AppAgentArgsTest`.

## Claude Code CLI

The `claude-cli` row of `AcpAgentRegistry` (`AgentDef.claudeCli()`), decided in
[ADR 0021](../decisions/0021-claude-code-cli-agent.md). `AgentCoordinator.claudeCliTransport` opens
`claudecli.ClaudeCodeAgent.server(config)` over an `InProcessAcpTransport`; the agent starts one `claude -p` process
per chat and translates between ACP and the CLI's stream-json.

- `ClaudeCli` (pure): `locate` finds the program (the `claudeCliAgentCommand` setting's first word, a path or a name;
  then the augmented PATH; then `~/.local/bin`, `~/.claude/local`, `~/.npm-global/bin`, `~/.bun/bin`,
  `~/.volta/bin`, Homebrew and `/usr/local/bin`, or `%APPDATA%\npm` and `%LOCALAPPDATA%\Programs\claude` on
  Windows, `.exe`/`.cmd` only); `command` builds the argv (`--permission-prompt-tool stdio`, `--permission-mode`,
  `--session-id` or `--resume`, `--model`, `--effort` when a level is picked, `--mcp-config <owner-only temp file>`,
  `--append-system-prompt-file <owner-only temp file>` holding `EDITORA_TOOLS_PROMPT` while the `editora` server is
  offered and `agentPreferEditoraTools` is on (a preference for Editora's tools, checked by `McpToolPromptTest`);
  a `.cmd` through `cmd /c`; `AskUserQuestion` is allowed and answered on the question card, see
  [ade-transcript.md](../ade-transcript.md#questions)); `scrub` removes `ANTHROPIC_*`, the Bedrock/Vertex/Foundry switches and the nesting
  markers (`CLAUDECODE`, `CLAUDE_CODE_ENTRYPOINT`, `CLAUDE_CODE_SSE_PORT`) after `ProcessRunner.applyUserEnv`.
- `ClaudeStream` (pure) parses the CLI's lines (`system/init`, streamed text and thinking deltas, whole assistant
  messages, tool results, `result`, control requests and responses; everything else `Ignored`) and builds what
  Editora writes. `ClaudeUpdates` turns events into `session/update`s: streamed text once (a whole message's text
  only when nothing of it streamed), tool cards with their file and, for a change, the diff from the text kept by
  the hook. A subagent's events are left out unless the client opted in to ACP's subagent sessions; then
  `ClaudeUpdates.route` sends each subagent as a child session `<chat id>/<agent_id>` (`system/task_started` →
  `subagent_update` running, `task_notification` or the `Agent` call's result → idle), its lines as that child's
  updates, and `ClaudeCodeAgent` asks the CLI for their text (`forwardSubagentText` in `initialize`), puts a
  subagent's `can_use_tool` on its child session and turns `session/cancel` on a child into `stop_task`
  ([ade-side-sessions.md](../ade-side-sessions.md#as-built-a1)).
- Start (`ClaudeCodeAgent.start`, its own thread): `claude auth status` first (`loggedIn: false` → the signed-out
  message), then the process, then `initialize` with the PreToolUse hook; its `models` are the model selector, its
  `commands` the panel's slash commands. A missing program, a refused start and a sign-in failure (at start, or a
  turn's `result`, a 401 or "Please run /login") end with a message that says what to do.
- Permissions: `can_use_tool` → `session/request_permission` with the edit's diff (`ClaudeEdits.after`); "Allow for
  this chat" returns the CLI's suggestions with `destination: session`. `ExitPlanMode` approved switches to Ask
  (`set_permission_mode default`, `config_option_update`). Modes: Ask `default`, Edit `acceptEdits`, Plan `plan`
  (`set_permission_mode` live); model changes are `set_model`.
- Before-write hook: `ClaudeCodeAgent.BeforeWrite` is `AgentCoordinator.beforeClaudeWrite`, which refuses an
  encrypted file, the config folder, VCS metadata, a project's `.editora`, or a buffer with unsaved text, then runs
  `recordBeforeWrite` (Local History, refused if not durable) and `AgentChangeSets.beforeAgentWrite`.
- After-write: an edit tool's successful result calls `ClaudeCodeAgent.AfterWrite`
  (`AgentCoordinator.afterClaudeWrite` → `Ops.reloadUnmodified`, `AgentOpsHost`): the file's open buffer, in any
  window, is reloaded at once unless it holds unsaved text (`reloadFromDisk`, `REASON_AGENT`). Only edit tools'
  cards (`ClaudeUpdates.editedPath`) carry a diff.
- Prompt: `promptContent` joins text, embedded files (`<attached uri=…>`) and links into text blocks; an `image`
  of a type the CLI takes (`ClaudeStream.imageType`: PNG, JPEG, GIF, WebP) becomes an `image` block with a base64
  `source`, another is named like a link. `promptCapabilities` advertises `image` and `embeddedContext`.
- Doctor's agent row (`DoctorCoordinator.claudeCliCheck`, pure) locates with `AgentCoordinator.locateClaude` and
  runs `ClaudeCodeAgent.signedIn` (the same `claude auth status`, scrubbed environment): signed out or unknown is
  a warning.
- Stop sends `interrupt`; with no `result` after `INTERRUPT_GRACE_MILLIS` (5 s) the process tree is killed and the
  turn ends `cancelled`. A prompt to a chat whose process is gone starts it again with `--resume` once the CLI kept
  the chat (a `result` arrived).
- Transcript: the CLI offers no way to read a session back, so `ClaudeTranscript` keeps what the panel was shown,
  per chat, in the config folder's `claude-cli-chats/<id>.jsonl` (owner-only; the newest 40; 8 MB each). `send`
  records the transcript's updates (`KEPT`: message, thought and prompt chunks, tool calls, plans; a message's
  streamed chunks are written as one at the next other update or `endTurn`); the prompt is recorded by
  `shownPrompt` (typed text, attachments by name). `session/resume` replays the file before it answers, so the
  panel shows it as the chat's past (`AgentCoordinator.replaying`); a tool call that never ended is shown
  `failed`. Delete… removes the file.
- Tests: `FakeClaudeCli` replays sessions recorded from the real CLI (`src/test/resources/com/editora/claudecli`;
  `scripts/claude-cli-fixtures/record.py` and `sanitize.py` make them; `signed-out.jsonl` is hand-written;
  `subagents.jsonl` was recorded with no account against `fakeapi.py`, a local scripted Messages API) for
  `ClaudeStreamTest`, `ClaudeUpdatesTest`, `ClaudeSubagentsTest`, `ClaudeCodeAgentTest` and
  `ClaudeCodeAgentSubagentsTest` (through `AcpClient`); `ClaudeCliTest` covers
  `locate`, `command`, `scrub` and `ClaudeEdits`. Opt-in live run:
  `mvn test -Dtest=ClaudeCodeAgentProbeTest -Dgroups=probe -Deditora.claudecli.probe=true`.

## The transcript model

What a chat shows lives in `com.editora.session.TranscriptModel` (pure, no JavaFX), not in the panel.
`AgentCoordinator` writes every transcript change to it as a `TranscriptEvent`: entries (prompts, reply and thought
chunks, tool calls, lines, failures, permission requests, turn summaries) and state (title, agent/model/mode labels,
usage, plan, busy). `AgentPanelView` draws the events in an `AgentPanel`; the coordinator's own panel is attached
when it is built. Any further view (the ADE window, [plan](https://claude.ai/artifact/NagiBATgnntP9xw1ri1jRr)) attaches
the same way and is first given the entries kept so far (neighbouring chunks joined, at most
`TranscriptModel.MAX_CHARS`) and the latest state. The model also keeps each turn's last plan, oldest first, at most
`TranscriptModel.MAX_PLANS` (`plans()`, `TranscriptModel.PlanRun`): the ADE's Tasks pane reads it
([ade-side-panes.md](../ade-side-panes.md)).

Plans an agent writes as Markdown (`plan_update`, unstable in ACP v1; `initializeParams` offers
`clientCapabilities.plan`) are `UpdateKind.PLAN_TEXT`, with the plan's id in `Update.planId`, and become
`TranscriptEvent.PlanText`. The model keeps one entry per plan id and gives its latest text in place, as it does a tool
call's updates. `plan_removed` is `UpdateKind.PLAN_REMOVED` and `TranscriptEvent.PlanRemoved`. An `items` plan is a
plain `PLAN` update with its id ([ade-transcript.md](../ade-transcript.md), "Plans an agent writes"). A written plan
with the text of a plan permission request, before or after it (`TranscriptModel.planAsked`), is marked
`PlanText.asked`, and views show it only on the request's card.

A permission request is the model's: `askPermission` shows it in every view, the first answer from any of them
wins (`settlePermission`), and the other views show it answered (`AgentPermissionCard.settledElsewhere`). The end
of a turn (`setTurnBusy(false)`) and `clear()` end requests still waiting, unanswered. Tests: `TranscriptModelTest`,
`AgentTwoViewsFxTest`.

An agent can withdraw a request it made with `$/cancel_request` (`params.requestId`; [ade-acp-v2.md
§4](../ade-acp-v2.md)). Codex's adapter does this for its open permission requests whenever its turn is cancelled, from either side.
`AcpClient` keeps each of the agent's requests until it is answered (`inbound`, keyed by the id's JSON). Whichever
comes first, the handler's answer or the withdrawal, removes the request and sends the only answer. A withdrawn
permission request is answered with the `cancelled` outcome, which every agent knows from `session/cancel`; any other
withdrawn request gets error `-32800`. The future the answer waited on is cancelled. `AgentSession.requestPermission`
then settles the card unanswered, or never shows it if it was not built yet. A withdrawal for an unknown or
already-answered id is ignored. Tests: `AcpClientCancelRequestTest`, and the withdraw cases in
`AgentCoordinatorSessionFxTest`.

An agent's subagents (ACP child sessions, opted in by `AgentSession`) are the model's `SubagentRun`s:
`subagent(patch)` makes or patches one, `linkSubagent` ties it to the parent's tool call, and `subagentStep` adds a
child call or child text to it; the events are `TranscriptEvent.Subagent` and `TranscriptEvent.SubagentStep`, which
views that draw no subagent card would ignore. A run's steps count toward the model's bounds, and a run that ends settles
its own pending requests. `AgentSession` routes an update or permission request whose `sessionId` is a run to it.
Tests: `TranscriptModelSubagentTest`, `AdeSubagentRunsFxTest`
([ade-side-sessions.md](../ade-side-sessions.md#as-built-a1)).

A run is drawn by `AgentSubagentCard`. In `AdeTranscript` it is the entry `AdeTranscriptEntry.Run`, which takes the
place of its call's `Tool` entry; the call's later updates are its report. Opened, its steps are entries of their own
(`RunCall`, one `RunMessages`) read from `runCalls`/`runTexts` and kept up to date while open; folding takes them
out. `AgentPanel.subagent` shows the same card folded only, with Show steps in the ADE. Stop calls
`AgentSession.cancelSubagent`. Tests: `AdeSubagentCardFxTest`, `AdeTranscriptCostFxTest`
([ade-side-sessions.md](../ade-side-sessions.md#as-built-a2)).

## Permissions: the approval card's scopes

Every agent's permission request (the Editora Agent, the Claude Code CLI agent, an external ACP agent) is drawn by
`AgentPermissionCard`, in the IDE panel and the ADE transcript alike. `AgentSession.requestPermission` decides how it
is asked, through `AgentPermissionGrants` (one per session) and the pure `com.editora.agent.PermissionScopes`:

- **The scope menu.** When an answer may be remembered, the agent's options are replaced by Allow once, Allow for
  this session, Always allow in this project, then the agent's own rejects as they were (`withScopes`). The two
  scoped allows are editor-side ids (`editora.scope.session`, `editora.scope.always`); the agent is always sent its
  own one-time allow (`resolve`), and the editor remembers the rest. A request with no one-time allow, or whose
  options already use those ids, keeps the agent's options. Under the answers a line says what a remembered answer
  covers.
- **What is remembered (a rule key, matched exactly).** A command (`rawInput.command`; the Editora Agent's
  `run_shell` sends it) is `shell:<program> <subcommand>` (`PermissionScopes.commandKey`, which `RunTools`'
  "Allow for this chat" uses too). There is no prefix, so the key is `shell=<whole text>`, kept for the session
  only, when the second word is a flag, a path or an assignment; when the program runs code, other commands or
  another machine (any `*sh`, `cmd`, `pwsh`, interpreters, `env`, `xargs`, `sudo`, `find`, `ssh`, …); when the
  subcommand runs its argument or sets up what later runs (`exec`, `run`, `x`, `dlx`, `shell`, `config`, `alias`,
  …); and when the text has any of ``; & | < > ` $ ( ) \`` or a line break. A change (`edit`, `delete`, `move`, or
  a diff) is `edit:project`, offered only when every file it names passes `AcpFsGuard.checkWrite` for the chat's
  folder: inside it, not through a link, not in `.git`/`.editora`, not in the editor's own configuration
  directory. Anything else is `ask:<kind>:<title>`, for the session only; an `execute` request that names no
  command gets no rule (one generic title could hide any command).
- **This session.** `AgentPermissionGrants` keeps the session's rules in memory; a later request with the same key
  is answered with the agent's one-time allow and no card. They end when the agent process exits or the session is
  disposed, and a session never sees another's.
- **Always.** Offered only for a command prefix or a change, only with a project, and, for a change, only when every
  file is inside the project itself (a chat's folder may be a worktree beside it). It is kept in
  `Settings.agentAllowRules` (project folder `PathKeys.key` → rule keys; schema v210), beside the MCP
  `mcpAllowedCommands`, never in the project (which the agent can write); it is a `ConfigImport` security key, so an
  imported zip never brings one. The rule is checked against each new request, so a kept `edit:project` never
  covers a file outside the project or in the editor's configuration. **Settings → AI Agent → Always-allowed
  requests** (`AgentRulesEditor`) lists them; Remove (the button, the right-click menu or the list's Remove key) takes one back.
- **Denies are not remembered.** No reject is kept by the editor. Esc, **Agent: Reject** and the ADE's Reject send
  the agent's one-time reject; when it offers only a standing one they end the request unanswered rather than send
  it. A standing reject goes only when the user picks it. With no rule (a change outside the folder), the card also
  drops the agent's own standing allow.
- **Keys.** The card never takes the focus. Once Tab reaches its answers, ↑ and ↓ move between them, Enter answers
  with the focused one and Esc denies; the grace period applies to keys too. **Agent: Allow for This Session**
  (`agent.permission.allowAlways`) answers the session scope; no command answers "Always". Each answer is a named
  button; the scoped ones carry what they cover as accessible help.
- **Preview.** A change shows its first `PREVIEW_LINES` (12) diff lines (`AgentDiffView.wrapped`) and **Show the
  whole change** for the rest.

Tests: `PermissionScopesTest` (prefixes and the dangerous cases, rules, menu), `AgentPermissionGrantsTest` (scope
semantics, no leak between sessions, Always outside the project), `AgentApprovalScopesFxTest` (keys, accessible
names, preview, a session rule end to end), `AgentRulesEditorFxTest`, `AgentPermissionFxTest`.

## The agent session

One chat is an `AgentSession` (`com.editora.ui`), which implements `AcpClient.Host`. It owns:

- the agent's `AcpClient` and ACP session: spawn, initialize, `session/new` or a reopen, adopt, dispose. A reopen is
  `session/load` when the agent said `loadSession` at `initialize`, since a load replays the chat as updates; else
  `session/resume`, which only reopens it (Codex's adapter replays nothing to a resume);
- its `TranscriptModel`;
- the inbox `PacedDrain` that applies what the agent sends at most once a frame;
- the file rules for `fs/read_text_file` and `fs/write_text_file` (`ServedText`, the open-buffer write, the
  closed-file write after a Local History copy), plus the Claude Code CLI's before/after-write hooks;
- its permission requests.

A session knows no panel. What it needs from where it runs comes through `AgentSession.Place`:

- the window's host and `Ops`, the lifecycle thread, the protected config directory, and attachment reading;
- `show` / `shown`: build the view that shows it;
- `busyChanged`, `started`, `activity`: the menu, the Chats list and the status bar.

`AgentCoordinator` keeps one session for its window's AI Agent panel (`session()`). It still implements
`AcpClient.Host` by handing each call to that session, so tests and callers are unchanged. It answers `Place` so
that only its own session drives the panel, the menu and the status bar.

The ADE window runs its chats on sessions of its own, each bound to an `AdeChatPlace` (`AdeSessions`), not on a
window's coordinator. Each runs its own agent and keeps its own record of what that agent read; it ends when the ADE
archives, deletes or replaces it, or when the ADE window closes. `startSession()` starts another chat on a window's
place, which no panel shows, ended with the window (`shutdown`); only tests use it now (ADE review 2026-12, L12).

Every chat in a window shares that window's buffers. Project services (ADE M2) take over the window's part. Test:
`AgentTwoSessionsFxTest`.

### Change sets per chat

Each session owns its turn change sets (`AgentSession.changes()`), and with them its turns, its Keep/Undo state and
its turn summaries (ADE M5, [ade-worktrees.md](../ade-worktrees.md#change-sets-per-chat)):

- The window's AI Agent panel session is built with the window's own `AgentChangeSets` (`Ops.agentChanges`), which
  MCP edits, terminal turns and the gutter review share. The IDE panel works as before.
- Every other session (every ADE chat, and `startSession()`) gets change sets of its own. Undoing a turn in one chat
  leaves another chat's files and turns alone.
- `AgentSession.beginTurn()` / `endTurn()` record the turn; `endTurn()` adds the turn summary to the session's own
  transcript. `AgentCoordinator.sendPrompt` calls them for the panel's session; `AdeChatLifecycle.sendTo` for an ADE
  chat.
- `AgentSession.putBack(file, expected, text)` puts text back as one undoable edit in an open buffer, or a
  conditional write with a Local History copy for a closed file. The ADE's turn Undo and Diff pane use it.

Test: `AgentChangeSetsPerChatFxTest`.

### Agents that write the disk themselves

Most ACP agents never call `fs/write_text_file`: claude-agent-acp, codex-acp and OpenCode write files themselves,
and so does a shell command any agent runs ([ade-acp-v2.md](../ade-acp-v2.md), V0). Such a write bypasses the
editor, so the turn would not know the file's text before it, and Undo, Review and Rewind would have nothing to put
back. `AgentSession` keeps that text in four layers, and the first that has it wins (layers 1–4 of
[ade-acp-v2.md §2](../ade-acp-v2.md)):

1. **Permission time.** Before `AcpClient` passes on a `session/request_permission`, it tells its host which files the
   call changes (`Host.beforeEdits`, from `AcpEdits.of`).
2. **The tool call.** It does the same for every `tool_call` and `tool_call_update` before `onUpdate`. A call is an
   edit when its kind is `edit`, `delete` or `move`, or when it carries a diff. Its paths go through
   `AcpFsGuard.checkWrite`, so a path outside the session folder, or in Editora's settings, is left out. While the
   call is pending or running, the session copies each named file that is not in the turn yet. A copy holds the
   text, size and modified time, and is read the way `fs/write_text_file` reads it.
3. **The call's end.** When the call completes or fails, each copy whose file changed joins the turn
   (`AgentChangeSets.beforeAgentWrite`), with a Local History copy and a reload of an unmodified open buffer. A
   rejected or failed edit leaves the file as it was, so it leaves no trace. A completed edit that was never announced
   while pending is worked out backwards from its diff (`AcpEdits.before`):
   - a whole-file diff gives its old text;
   - a snippet found exactly once in the file is put back;
   - a diff with no old text is a new file;
   - anything else is not guessed.
   A copy whose call never ended joins the turn at turn end if its file changed.
4. **The turn baseline.** In an ADE chat that runs in its own Git worktree (`Ops.ownWorktree`, from the chat's
   record), the prompt goes only once the working tree is kept as a tree object (`AgentTurnBaseline`). The tree is
   written through a copy of the worktree's index, so git hashes only what changed and the worktree's own index is
   never touched. The prompt waits at most 2 s; past that, the turn has no baseline. When the answer comes, each file
   that differs from the tree and is not in the turn joins it with its text from the tree, before the caller hears
   the turn's end. A binary file, a file over 16 MiB, an encrypted file and anything past 200 files are left out.
   Your own checkout, or a linked worktree you opened as a project in an IDE window, never gets a baseline: your
   edits there would pass for the agent's (decision D4).

The Claude Code CLI (its PreToolUse hook) and the in-process Editora Agent (its writes go through the editor) keep
their own before-texts, so these layers skip them. An agent served through `fs/write_text_file` (Gemini, Qwen) still
has its write recorded there first. The copy is committed only after the write, so the buffer's text is never
replaced by the disk's.

Measured on this repository's worktree (9,262 tracked files, warmed JVM): the tree at turn start takes 17 ms
(median of 15), or 30 ms the first time; the catch-up at turn end takes about 25 ms. Both run off the FX thread.

Tests: `AcpEditsTest`, `AcpClientEditHintsTest`, `AgentTurnBaselineTest`, `AdeChatOwnWorktreeTest`, and the
`#disk…` cases in `AgentCoordinatorSessionFxTest`, which run against `FakeAcpAgent`.

### Rewinding several turns

Rewind to here ([ade-transcript.md](../ade-transcript.md#rewind-to-here)) puts back what a prompt's turn and every
later turn of the chat changed. It works over the change sets:

- `AgentChangeSets.beginTurn` returns the turn's number. `AgentSession.beginTurn` records it in the session's
  `AgentRewindBook`, beside the transcript's number for the prompt (`TranscriptModel` numbers each `UserPrompt` by
  the turn it starts, and a clear does not restart the count).
- `AgentSession.endTurn` gives the book the turn's files. The turn summary's off-FX read (`textsLeft`, one read per
  file, used for both) hashes each file as the agent left it. A file whose hash differs later was edited since.
- `AdeRewind` takes the turns newest first. Each file goes back to its text before the oldest of them that changed
  it: from `AgentChangeSets.turn(n)` while the change sets keep that turn and the file is as the agent left it, else
  from Local History's copy from before the turn (`AdeRewind.pick`). Created files are left, as Revert Turn leaves
  them. It shows the files and asks first, refuses while a turn runs, and puts each file back with
  `AgentSession.putBack`.
- The book keeps paths and hashes for 100 turns, more than the change sets' 20, so a turn whose texts were dropped
  still names its files for the Local History fallback. Like the change sets, it lives in memory only.

Tests: `AdeRewindFxTest`, `AdeRewindSessionsFxTest`.

## The session catalog

`com.editora.session.SessionCatalog` (pure, ADE milestone M1c) keeps every chat in
`<configDir>/sessions/index.json`, one `SessionRecord` each: its own id (also the name of its transcript file
`sessions/<id>.jsonl`, reserved by `transcriptFile(id)` and deleted with the chat; nothing writes it yet), agent,
agent session id, project folder, worktree folder/branch/base, title, `Status` (`IDLE`, `WORKING`, `NEEDS_YOU`,
`DONE`, `FAILED`), model, mode, pinned, archived, unread, created/updated (epoch ms), last recap and pull request.
There is no cap; an archived chat stays until it is deleted. It offers `list` (newest first), `find`,
`findByAcpSessionId`, `children`, `family`, `observe`, `add`, `update`, `rename`, `archive`, `delete` and `deleteAll`; every change rewrites the whole
index with `AtomicFileWrite`, so a failed write leaves the previous index on disk (the change stays in memory, the
failure goes to the `saveFailures` consumer). A chat stored as `WORKING` is read back as `IDLE`. An index that does
not parse is moved aside to `index.json.corrupt-<ms>` before anything writes; one from a newer build is copied to
`index.json.v<n>.bak` and read as far as this build understands it. The JSON is read field by field
(`SessionCatalogJson`), so one bad entry is skipped, not the file.

`importLegacy` (run by `SessionCatalog.open`) brings in the old `agent-sessions.json` once (`LegacySessionImport`):
schema 1 and 2, and a bare array; seconds become milliseconds; a schema 1 entry with no agent is Claude Code's. An
imported chat's id is derived from its agent session id, and one whose agent session id is already in the catalog is
skipped, so a second run adds nothing. After a successful import `legacyImported` is stored in the index and later
runs do nothing. A missing or malformed old file imports nothing, writes nothing, and is tried again next time. The
old file is never changed, for a downgrade. Tests: `SessionCatalogTest`, `SessionCatalogMigrationTest`.

**Side sessions** (schema 2, milestone S1 of [ade-side-sessions.md](../ade-side-sessions.md)). A `SessionRecord` may
name the chat that started it: `parentId` (null for a top-level chat), `startedBy` (`USER` or `AGENT`) and, on a
parent, `notesSeenAt` (the newest child turn end its agent has been told about, epoch ms). `SessionCatalogJson`
writes them only when set. `add` and `update` keep the links whole and throw `SessionCatalog.FamilyRefused`, whose
`Refusal` says why, for a parent that is not there (`PARENT_MISSING`) or is archived (`PARENT_ARCHIVED`), a chat that
would be its own ancestor (`CYCLE`), and a chat more than `MAX_DEPTH` (2) levels below its top chat (`TOO_DEEP`, D6;
moving a chat counts the children it takes along). A change that keeps a chat's parent, or makes it top-level, is
never refused, so the children of a parent archived later keep their link. `refusalForChildOf(parentId)` asks the same
question before a child exists. `children(id)` (newest first) and `family(id)` (the top chat, then each child followed
by its own children) answer, like `list` and `find`, from a `View` rebuilt under the lock with each change and read
without it; a catalog with no side sessions builds no children map. `delete(id)` and `deleteAll(ids)` make the
children of a deleted chat top-level unless they are deleted too (D9), in the same single write. An index read with a
broken link (a missing parent, a cycle, a chain too deep) keeps every chat and drops only that link, with a warning.

Schema 1 → 2 adds nothing: every chat in a schema-1 index reads as top-level, and the index is written as schema 2 at
its next change. A downgrade loses no chat: a build that knows only schema 1 copies the schema-2 index to
`index.json.v2.bak`, reads every chat (it ignores fields it does not know), and writes the index back without the
links. When this build then reads a schema-1 index beside that copy, `restoreLinks` gives the chats still there their
links back from it (a chat the older build deleted stays deleted; a link to one is dropped as broken), writes the index
at once and renames the copy `index.json.v2.bak.restored`, so the next downgrade keeps a fresh one. Tests:
`SessionCatalogFamilyTest`, `SessionCatalogMigrationTest`; `StoreShapeGuardTest` pins `SessionRecord`'s shape to the
schema version.

`SessionCatalogs.open()` opens the catalog once, off the FX thread, and caches it. The IDE adds its chats as
they start: `AgentOpsHost.rememberSession` runs one find-or-add task on the catalog's ordered chain
(`SessionCatalogs.run(Consumer)`): it finds the record with that agent session id and touches it (and, when
it was remembered in another folder, sets that as its worktree folder), or adds one (a private folder is stored as
`""`). Rename… and Delete… in the Chats column rename and delete the record the same way. Every catalog write, the
IDE's and the ADE's, goes through that chain, and `shutdown()` waits up to two seconds for the tasks still queued.

The Chats column lists the catalog too (decision 7 in [ade-plan.md](../ade-plan.md)): `SessionCatalogs.chats`
keeps one list for every window, the catalog's chats that are not archived and have an agent session, as
`AgentSessionHistory.Entry` rows (`CatalogChats.entryOf`: `updatedAt` in seconds; the worktree's folder, else the
project's). It is taken and observed by a task on the chain, and kept on the FX thread. `agent-sessions.json` is
still written, as a mirror for a downgrade, but no longer read for a list. The ADE window's sidebar is the same
catalog; see [ade-sessions.md](../ade-sessions.md#the-ides-chats-list-is-the-same-catalog).

## The Chats column

`AgentSessionsSidebar`, at the left of `AgentPanel` (an `HBox` with the chat column), lists
`AgentCoordinator.chatsFor(history, projectRoot)` newest first, filtered by the words of its search field
(`filter`, pure), the open session marked (`:current`). A chat with no folder (`""`, a private one) is no project's
(`AgentCoordinator.folderOf`). `wireChats` gives it its rows from `Ops.withSessionHistory` (in the IDE,
`SessionCatalogs.chats`: the session catalog above; refreshed on every change of that list, on
`refreshPanelHeader` and on a project change) and its actions: open → `resumeSession`, Rename… → `host.promptText` →
`Ops.renameSession` (the catalog, and the `agent-sessions.json` mirror), Delete… → an `OverlayInput` confirmation →
`Ops.forgetSession` (the same two) and, for the in-process Editora Agent, `EditoraAgent.deleteChat` off the FX
thread (deleting the open chat disposes the session first). It shows by itself from `AgentPanel.CHATS_AUTO_WIDTH`
(760 px) until the header's clock (`agent.toggleChats`) is used. The catalog has no cap; the mirror keeps the 40
newest (`AgentSessionHistory.MAX_ENTRIES`).

## Worktree chats

`agent.newChatInWorktree` (`AgentCoordinator.newChatInWorktree`) asks for the task and picks an
`AgentWorktrees.Place` (pure: the task's first words as a name, branch `agent/<name>`, folder `<repo>-agent-<name>`
beside the repository, `-2`… when taken). `AgentOpsHost.startWorktreeChat` adds it through
`GitBranchCoordinator.addWorktree` (Git's own boundary and messages), trusts it when the project is trusted, opens it
with `openWorktree` (a project window of its own, dropped with the worktree) and hands the task to
`WindowManager.applyAgentLaunch` (agent layout + first prompt). The Chats column lists `chatsFor(history, root,
agentTrees)`: this folder's chats and those of the repository's linked worktrees on `agent/…` branches
(`agentWorktrees`, from `git worktree list`, re-read when the history changes). `AgentActivity` (one per process, FX
thread) holds each window's agent state by project folder, set from `Ops.agentActivity`; every Chats column listens
(weakly) and shows a worktree chat as working or waiting. A worktree chat's menu: open (`openWorktreeChat`: its
window, `--resume`-style), Merge into <branch> (`GitBranchCoordinator.commitThenMerge`: `add -A`, `commit -m <title>`
in the worktree, then `merge`, refused while its agent works), Remove Worktree… (`WindowManager.closeWindowFor`,
then `removeWorktree` with its questions).

`agent.moveChatToWorktree` (`AgentCoordinator.moveChatToWorktree`) moves the open chat instead: Editora Agent only
(its chat is kept by `ChatStore` and reopens in any folder; tool paths are relative to the session folder), between
turns, with nothing unsaved (`Ops.unsavedFiles`), and not from an `agent/…` branch. The place is named for the chat's
title. `GitBranchCoordinator.moveChangesToNewWorktree` adds the worktree first, then `stash push --include-untracked`
at the root, `stash apply <sha>` in the worktree, and drops that stash by its commit (the stash list is shared, so it
is found again by hash, not by index). With nothing to stash the worktree is just added; a failed apply leaves the
changes in the stash and says so. Then the coordinator's `moved` step disposes the session here, clears the panel and
re-records the history entry with the worktree as its `cwd`, so the worktree window's `applyAgentLaunch(…, resume)`
finds the chat as its newest.

## Codex

The Codex provider uses `Settings.codexAgentCommand` (default `codex-acp`) and the adapter's
existing login. Editora does not install the adapter: it is the npm package
`@agentclientprotocol/codex-acp`, beside `@openai/codex` and its `codex login` (the user guide's
[AI page](https://editora-project.dev/docs/ai) says how). Plain `codex` starts a terminal UI and is
not an ACP server. The adapter is maintained at
[agentclientprotocol/codex-acp](https://github.com/agentclientprotocol/codex-acp).

`CodexAiClient` creates an independent ACP process/session for each action in a temporary
working directory. It selects `read-only` before prompting, refuses client filesystem requests
and permission approvals, and forwards only assistant message chunks. A blank model uses Codex's
default; endpoint and API-key settings are ignored. Inline completion is disabled for Codex.

## Claude Code CLI

`AiProvider.CLAUDE_CLI` runs each action through the official `claude` program in print mode, signed in as the
user, so actions bill their Claude plan. It shares the AI Agent's program setting
(`Settings.claudeCliAgentCommand`, found by `AgentCoordinator.locateClaude`): its first word is the program, the
rest go right after it. `ClaudeCliAiClient` writes the action's system prompt to a file in a private temporary
folder, starts `ClaudeCli.actionCommand` there through `ClaudeCodeAgent::startScrubbed` (the same environment
scrub as the agent, so an exported `ANTHROPIC_API_KEY` cannot redirect billing), writes the prompt to stdin and
streams the `text_delta`s of the stream-json output. The command switches off every built-in tool (`--tools ""`)
and MCP server (`--strict-mcp-config`), uses plan mode and saves no session; `--system-prompt-file` replaces
Claude Code's own system prompt (a file, because a multi-line argument does not survive `cmd /c` on Windows).
`ownsLogin()` (Codex and the CLI) hides endpoint and key fields and disables inline completion. The Test button
runs `claude auth status` instead of a model request. `aiModelClaudeCli` (schema 207) is its own model field;
blank is the CLI's default.

## LM Studio / Bionic

`AiProvider.LMSTUDIO` uses the same request/SSE dialect as `OPENAI`. It has dedicated
Settings fields for endpoint, model, completion model and optional API token. The
103→104 additive migration preserves existing providers and credentials. The blank
endpoint resolves to `http://127.0.0.1:1234/v1/chat/completions`; `AiEndpoints.resolve`
also accepts a server URL or `/v1` base. A blank inline model uses the local actions
model. Anthropic environment credentials never back either local provider.

The `lmstudio` ACP preset launches a separately installed OpenCode CLI (`opencode acp`).
`LmStudioAgent` builds `OPENCODE_CONFIG_CONTENT` for that child process, using a dedicated
`editora-lmstudio` provider and setting both the main and small model. The preset lists
only that provider as enabled. It does not modify project/global OpenCode files;
OpenCode still merges its other settings, tools and permissions according to its own
configuration rules. Admin-managed OpenCode policy can take precedence over the inline
configuration. The optional token is passed through a separate child environment variable,
never embedded in argv or the generated JSON. Remote cleartext credentials are refused,
matching the direct AI client’s guard.

The model identifier is required for the agent preset because OpenCode needs a model
catalog entry. The preset reads it from the LM Studio / Bionic provider's AI Actions fields,
whether or not AI actions are enabled, when a session starts, so a changed model, endpoint or
token applies from the next agent session. The preset’s command override is independent of the
ordinary OpenCode agent.

Bionic supplies local inference here; OpenCode supplies the coding-agent loop and ACP.
There is no dependency on a Bionic ACP command or its cloud subscription. Reference protocols:
[LM Studio Chat Completions](https://lmstudio.ai/docs/developer/openai-compat/chat-completions),
[Bionic Local Model API](https://lmstudio.ai/blog/muse-glimmer),
[OpenCode LM Studio provider](https://opencode.ai/docs/providers/#lm-studio), and
[OpenCode configuration precedence](https://opencode.ai/docs/config/#precedence-order).

## ACP selectors

Most agents (OpenCode, Codex, Qwen Code, the Claude Code adapters) expose mode, model and effort through ACP
`configOptions`; Gemini CLI still offers only the legacy `models`/`modes` objects. `AcpJson` prefers recognized
select categories (`mode`, `model`, `thought_level`) and flattens option groups. For each category, the config option
is the only path where one is offered (G10, [ade-acp-v2.md](../ade-acp-v2.md) §6): `AcpClient` switches it with
`session/set_config_option` and the advertised selector id, and sends `session/set_model` / `session/set_mode` only
for a category the agent offers the v1 way.

`AcpClient` keeps the session's whole state (`sessionConfig`): the answer that opened the session, with each config
answer's `configOptions` put in (`AcpJson.withConfigAnswer`: a `set_config_option` result or a
`config_option_update` carries the whole options list and nothing else) and each mode or model a v1 request or a
`current_mode_update` moved put in (`AcpJson.withCurrent`). The chips are parsed from that state whole. An agent that
mixes the two (Qwen Code: models the v1 way, effort as an option) used to lose its model chip on an effort switch,
and an answer with no list emptied every chip. A child session's config answer leaves the parent's state alone.
`AgentCoordinator` applies selector updates on the FX thread and ignores updates for a different session. See the
[ACP selector specification](https://agentclientprotocol.com/protocol/v1/session-config-options).

## Editora's tools for external agents

An external agent (and the Claude Code CLI) gets Editora's MCP server through `session/new` and
`session/resume`'s `mcpServers`: `Ops.editoraTools()` answers one `editora` server, the relay
`editora mcp --config-dir <dir> --root <folder>` (`AgentOpsHost.editoraServer`), while
`agentEditoraTools` and MCP are on. The IDE panel names its window's folder, an ADE chat its own
(`AdeChatPlace`). The relay sends the folder in the `Editora-Root` header, and `McpServer` answers the
calls that name no file through `McpBridge.scopedTo(folder)` (`McpWindowRouter.Scoped`: the window
or session that holds the folder). The Editora Agent is offered none: its tools are in-process. The
Claude Code CLI is also asked to prefer them (see Claude Code CLI above); ACP has no way to ask
other agents. The ADE side, and the server with only the ADE open:
[ade-sessions.md, Editora's tools](../ade-sessions.md#editoras-tools).

## Agent and MCP writes

Two channels let a program other than the user change documents: the ACP agent's
`fs/write_text_file` (`AcpClient` → `AgentCoordinator`) and the MCP server's `edit_buffer` /
`save_buffer` (`McpTools` → `WindowMcpBridge`). Neither asks the user before each write, so
each of them keeps to these rules:

- **One path.** `AcpFsGuard` resolves the agent's path inside the session folder and returns
  it; `AcpClient` hands that absolute path to the host, and the host refuses anything that is
  not absolute. MCP rejects an empty or relative `path`. Nothing is ever resolved against the
  editor's own working directory. `AcpFsGuard` also refuses writes into the configuration
  directory and into version-control metadata (`.git/`, `.hg/`, …).
- **MCP stays with the project and the open files.** `open_file` is the one MCP tool that has the
  editor fetch a file by path. `McpAccess` opens it only when it is canonically inside the
  window's project folder (`PathContainment`, so a link out of the project is outside) or
  already open in the window; a window with no project opens nothing new. Everything else MCP
  reads or writes is a buffer the user or that rule put there. `edit_buffer` and `save_buffer`
  refuse a buffer whose file is in the configuration directory or in version-control metadata,
  wherever it is and whoever opened it. `execute_command` is not confined: it runs any
  registered command, as the enable-MCP notice says.
- **A throwaway checkout is not listed.** A file no window has opens its repository's project
  (`McpWindowRouter`). A linked worktree or a repository in the temporary folder
  (`McpAccess.throwaway`) gets a `ProjectManager.createTemporary` project, which its window's
  close drops; any other repository is listed, as Open Folder lists it.
- **A buffer is written through the buffer.** If any window has the file open, the write is an
  undoable whole-document edit of that buffer and nothing reaches the disk until the user
  saves.
- **A file with no buffer is recoverable.** Its previous text goes to Local History first
  (the write is refused if that fails), the replacement keeps the file's charset, byte-order
  mark and line endings (`AgentFileWrites`), and the write is conditional on the bytes that
  were snapshotted.
- **No stale overwrite.** `ServedText` remembers a digest of what each document last looked
  like to the agent (`fs/read_text_file`, `read_buffer`, or its own last write). A
  whole-document write is refused when the text changed since, or when the buffer holds
  unsaved text the agent never read; the error names the read to repeat.
- **Narrow by default.** MCP checks arguments against the schema it publishes: an unknown
  name, a wrong type or an empty `path` is an error, never "the active buffer" or "the whole
  buffer". Replacing a whole buffer takes `replace_whole_buffer: true`. Targeted edits match
  against the whole document, as `read_buffer` returns it, also when the buffer is narrowed.
- **Reports are true.** `save_buffer` waits for the write and answers `saved` only when the
  bytes are on disk. A call that timed out before the FX thread started it is cancelled
  (`FxCall`), so a reported failure is not applied later.
- **A proposal waits for the user.** `propose_edit` (and `edit_buffer` while the
  `mcpEditsNeedApproval` setting is on) works out the new text on the MCP worker as `edit_buffer`
  would, computes the diff there too, and opens a `ProposalPane` tab (`ProposalTabs`): a read-only
  `DiffViewerPane` of the buffer now and after, the agent's reason, a reason field, Reject and
  Accept. The worker waits up to 4 minutes (`WindowMcpBridge.PROPOSAL_WAIT_MILLIS`, inside the stdio
  relay's 5-minute request limit). Accept applies the edit as one undoable `applyPreparedWholeText`
  only when the buffer's version is the one proposed against; text typed meanwhile is never
  overwritten, and the agent is told to read and propose again. Closing the tab rejects; no answer
  in time closes the tab and answers `timeout`, unless the user decided at that moment
  (`WindowMcpBridge.settle`). Closing the window rejects its proposals (`ProposalPane.windowClosed`).
- **A cancel stops a call only before it commits.** Every cancellable call (an MCP task, or a plain
  `tools/call` that `notifications/cancelled` names by id) runs with an `McpCall` bound as
  `McpBridge.CALL`. A cancel interrupts it. Just before it changes what the user approved (an
  accepted proposal, a command the user let run), the call asks `McpBridge.commit()`: false means
  it was cancelled first and changes nothing; true means a later cancel is refused, so the client
  is told the real outcome. `FxCall` drops a queued task whose caller is interrupted.
- **An agent cannot change what it may do unasked.** `McpAccess.commandRefusal` refuses the plugin
  and trust commands and `McpAccess.SAFETY_COMMANDS` (the MCP approval switches, MCP and Claude Code
  on/off, read-only, Local History, crash recovery, admin save, remote execution, remote images).
  A test checks that each listed id is a registered command, so a rename cannot drop one.
- **The permission dialog cannot be answered by accident.** It opens with the focus on
  "reject once" (else Cancel), has no default button, and ignores keys and button presses for
  a moment after it appears.

## Verification

Use a loopback fake server to exercise streaming, health checks, optional authentication,
and request bodies without contacting a paid service. Pure tests cover local settings
round trips/migration, endpoint normalization, generated OpenCode configuration, and
credential isolation. UI tests cover switching providers without overwriting hidden fields.
Live smoke tests need a running local server and an installed OpenCode CLI; use a scratch
working directory and a harmless prompt rather than sending repository content.

`CodexAiClientTest` covers the ACP handshake, streaming, refused writes and permissions,
cancellation, timeout, startup and authentication errors. To run the opt-in live Codex probe:

`ClaudeCliAiClientTest` replays the CLI's stream-json through a fake `Process`: the argv, system prompt file and
stdin Editora sends, streamed text, failed and signed-out turns, a missing program, cancellation and the
`auth status` check.

```sh
mvn test -Dtest=CodexAiProbeTest -Dgroups=probe -Deditora.ai.codex.probe=true
```
