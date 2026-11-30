# MCP server and AI agent review — 2026-11-29

Scope: everything MCP and agent that is new since `v0.29.0` (the `feat(mcp)`, `fix(mcp)`, `feat(agent)` and
`fix(security)` commits, about 5.7k lines in `com.editora.mcp` plus the window side). That is:

- `mcp/**`, including `mcp/ide` (Claude Code's IDE connection and its lock file)
- `ui/WindowMcpBridge`, `WindowMcpSupport`, `WindowMcpHost`, `McpAccess`, `McpCommandPrompt`, `FxCall`
- `propose_edit`, both as a plain call and as an MCP task (the 30-minute wait, edit before Accept, the approval flow)
- the `editora mcp` stdio relay and `editora hook`
- resources, prompts, notifications, and protocol revision negotiation (2026-07-28 and earlier)
- `test_results`, `debug_state`, the code-intelligence tools and Local History
- the AI Agent panel with its per-turn review and revert (`AgentCoordinator`, `AgentChangeSets`, `DiffCoordinator`)
- `integrations/claude-desktop`, and the Claude Code plugin in `integrations/claude-code`

Reviewed at `origin/master` 9eabc5c75 (0.29.1-SNAPSHOT). The line numbers below are at that commit. Out of
scope: `com.editora.dap` and the debug UI (another review is under way), and plugins (reviewed 2026-11-28).

Method: three parallel reviewers covered the tool surface and approvals; protocol, tasks and notifications; and the
relay, integrations and agent panel. The lead covered the HTTP server, `mcp/ide` and the window lifecycle, then
re-read the evidence for every High and Medium before ranking. "Code" means traced by reading. "Test" means
reproduced by the regression test this PR adds, which fails before the fix and passes after it.

**Sound:**
- Both servers bind loopback only (`McpServer.java:99`, `WebSocketServer.java:62`).
- The bearer token and the IDE token are compared in constant time (`McpServer.java:584-594`,
  `ClaudeIdeServer.java:151-155`).
- `/mcp` and `/hook` refuse any `Origin` that is not absent or loopback, and a browser preflight gets 401.
- The config folder is made 0700 before `mcp-endpoint.json` is written. The IDE lock file is created 0600 before
  the token goes into it, then moved into place.
- A stale endpoint file is reaped by pid plus start time. Only Editora's own lock files are reaped.
- The token is never in argv or the environment: the relay, the hook and the agent's `editora` MCP server all read
  the endpoint file.
- The relay and the hook send the token to loopback HTTP only. The relay uses `NO_PROXY` and follows no redirects.
- `open_file` containment is canonical, so a link out of the project is refused.
- No write tool touches the config folder or VCS metadata, links included.
- `FxCall` cancels work the FX thread has not started.
- The command question defaults to Don't Run.
- Hooks use exec form and never block Claude Code.
- `AcpFsGuard` confines the ACP agent: canonical paths, symlinks refused, 16 MB cap, encrypted files refused.
- The read tools only use language servers that are already running.

## Fixed in this PR

Both Highs and all ten Mediums (1–12) are fixed, plus the cheap half of Low 13. Each fix has a regression test.

The follow-up PR fixes Lows 14–43 (25 by documenting it), again each with a regression test that fails without the
fix. Where the table says "decision taken", the follow-up applied the default named under Decisions below.

## Findings

| # | Sev | Finding | Evidence | Verified | Status |
|---|---|---|---|---|---|
| 1 | **High** | **An agent can switch off the asking that guards it.** `commandRefusal` refuses only plugin and trust commands. `mcp.toggleEditApproval` and `mcp.toggleCommandApproval` are ordinary commands: `execute_command` runs them, and `list_commands` offers them. The same holds for `view.toggleMcp`, `claudeIde.toggleTrial`, `agent.toggleEditoraTools`, `view.toggleReadOnly`, `view.toggleLocalHistory`, `view.toggleCrashRecovery`, `view.toggleAdminSave`/`file.saveAsAdmin`, `remote.toggleExecution` and `view.toggleMarkdownRemoteImages`. With command asking off, one call turns edit approval off and the next `edit_buffer` + `save_buffer` land unseen. With asking on, one Run on a harmless-looking toggle is enough. `ConfigImport` claims these keys are barred for MCP "too", but they were not. | `ui/McpAccess.java:79-90`; `ui/WindowCommandRegistrar.java:3180-3206`; `ui/WindowMcpBridge.java:361-371`; `config/ConfigImport.java:113-130` | code + test | **Fixed**: `McpAccess.SAFETY_COMMANDS` plus any `mcp.toggle*` are refused and unlisted. The test checks every id is a registered command. |
| 2 | **High** | **A session given up while it starts is adopted, and its prompt runs unseen.** `openSession` disposes the new process only when it fails, and `adoptSession` sets `client = fresh` unconditionally. New Session, another agent, AI off, or closing the window while an npx adapter is still starting (several seconds) leaves the agent to come up afterwards. The queued prompt is then sent, the agent writes closed files through `writeClosedFile`, its permission dialogs are owned by a closed window, and the process lives until the JVM exits. | `ui/AgentCoordinator.java:639-650, 687-692, 1439-1466` | code + test | **Fixed**: a generation counter. `disposeClient` bumps it; a session asked for under an older generation is disposed and dropped silently (`Abandoned`). |
| 3 | Medium | **A cancel after Accept: the edit is applied, but the client is told nothing changed.** `McpTasks.cancel` marks the task cancelled and interrupts it. If that lands after the user's Accept, the interrupt hits the apply step, which FxCall had already queued, so the FX thread applies it. `legacyResult` then says "cancelled; nothing was changed", and the agent may re-apply the change another way. TTL eviction, `makeRoom` and `stop()` do the same. Separately, an Accept clicked as the wait ran out lost to the timeout: the tab closed as accepted and nothing was applied. | `mcp/McpTasks.java:156-206, 328-336`; `ui/WindowMcpBridge.java:699-746` | code + test | **Fixed**: `McpCall` adds a point of no return, `McpBridge.commit()`. A cancel before it stops the call; one after it is refused, and the result is the truth. `WindowMcpBridge.settle` keeps a decision made at the deadline. |
| 4 | Medium | **A cancel while the diff is worked out or the tab is built leaves an orphan proposal tab.** An interrupt during `DiffEngine.compute` or the `openProposal` FX call made FxCall throw, but its queued task still ran later. The tab then opened with a decision nobody waits for, and Accept applied nothing. | `ui/FxCall.java:90-104`; `ui/WindowMcpBridge.java:684-693` | code + test | **Fixed**: FxCall cancels a queued task whose caller is interrupted. A task that has started is waited for, and the interrupt is kept. The proposal checks for an interrupt before it opens the tab. |
| 5 | Medium | **`notifications/cancelled` is ignored for a plain `tools/call`.** It got 202 and nothing else (the relay forwards it). A plain `propose_edit`, or `edit_buffer` with approval, kept its tab and question open for minutes after the client gave up, and an Accept then applied the edit unseen. The spec says the receiver SHOULD stop processing. | `mcp/McpServer.java:263-266, 336`; `mcp/McpStdio.java:324-330` | code + test | **Fixed**: plain calls are tracked by JSON-RPC id and cancelled up to the commit point. With no sessions, an id shared by two calls in flight cancels neither. A client-posted response now gets 202 too (Low 19, part). |
| 6 | Medium | **A proposal pending in a window that closes is never decided.** `disposeWindow` disposes buffers and viewer tabs but not `ProposalPane` tabs, so the call waits 30 minutes (4 for a plain call) for a tab nobody can see. Meanwhile the running task keeps the closed window's `McpTools` and `MainController` reachable through `rebind`. | `ui/WindowLifecycle.java:84-120`; `mcp/McpServer.java:89-92` | code + test | **Fixed**: a closing window rejects each of its proposals, with the reason `ProposalPane.WINDOW_CLOSED`. |
| 7 | Medium | **`todo_scan` returns decrypted lines of open encrypted files.** `scanForMcp` puts every buffer's text into the scan, `.gpg` ones included, and `todo_scan` returns `lineText`. `find_in_files` skips encrypted buffers. ADR 0017 says their text stays in Editora. | `ui/TodoCoordinator.java:421-436`; `ui/WindowMcpBridge.java:1275-1300` (cf. `:334`) | code + test | **Fixed**: an encrypted buffer is scanned as empty, so neither its plaintext nor the file on disk reaches the client. |
| 8 | Medium | **The selection tools send an encrypted buffer's selected text.** `selectionOf` has no encryption check, and it feeds `get_selection`, the `explain_selection` prompt and Claude Code's `selection_changed`, which is pushed on every selection change. | `ui/WindowMcpBridge.java:1174-1191`; `ui/WindowMcpSupport.java:186-200`; `mcp/ide/ClaudeIdeServer.java:247-257` | code + test | **Fixed**: an encrypted buffer's selected text is `""`; the position is still given. |
| 9 | Medium | **A subscribed Git status runs `git status` once a second.** For each watched URI, every look (`WATCH_MILLIS = 1000`) calls `resourceStamp`, which runs a real `git status --porcelain=v2` plus a diff on the lane the user's own refreshes wait on. `editora://reviews` reads every thread's file. Legacy subscriptions are one shared set that only an explicit unsubscribe clears, so a subscriber that left keeps it running while any stream is open. | `mcp/McpNotifier.java:43, 118, 198-231`; `mcp/McpTools.java:180-189` | code + test | **Fixed**: Git status and reviews are read once every `SLOW_EVERY` (5) looks. Files (a number) and diagnostics are still read every second. The shared set is Low 14. |
| 10 | Medium | **`editora hook` drops any Write larger than 1 MiB.** It parses only the first MiB of the hook input, and a Write's input carries the whole new content. The cut JSON fails to parse, no `pre` is sent, and Agent: Review Changes and Revert Turn never show the file it overwrote. | `mcp/McpHook.java:56` | code + test | **Fixed**: the input is read as a stream, keeping only the fields it needs and skipping the rest. |
| 11 | Medium | **Reverting an older turn takes later turns' changes back without saying so.** `restore` sets the whole buffer to the turn's before-text, whatever the buffer holds now. Picking turn 3 also undoes turn 5's edits to the same file, and the question does not mention it. | `ui/DiffCoordinator.java:1814-1859`; `ui/AgentChangeSets.java` | code + test | **Fixed (warning)**: the question names the later turns that changed the same files (`AgentChangeSets.laterTurnsTouching`). Your own edits since the turn are still not detectable, because the turn keeps no after-text (decision below). |
| 12 | Medium | **The AI Agent panel ignores folder trust.** No trust check guards `ensureSession`, so an agent starts in an untrusted clone at the first prompt. LSP, debug, Git filters and Python all wait for trust. An ACP adapter built on the Claude Agent SDK may load the project's settings sources: the repository's `.claude/settings.json` hooks and `.mcp.json` servers. The Claude Code CLI asks first in a terminal; the ACP path does not. | `ui/AgentCoordinator.java:625-631`; `ui/AgentOpsHost.java:24-31` | code + test | **Fixed**: the first prompt in an untrusted project folder asks to trust it (`TrustPrompts.agentFolder`, new text in all six catalogs). Declining starts nothing. A resumed session in the window's project asks too. |
| 13 | Low | **Task edge cases.** A task whose work throws an `Error` stays `working`, and `tasks/result` blocks a thread for good. A cancel between `tasks.put` and the thread being assigned is lost. | `mcp/McpTasks.java:138-166` | code + test | **Fixed** (cheap, same code): the call exists before the task can be seen, and the task ends in `finally`. |
| 14 | Low | **Legacy subscriptions are global.** Every GET stream gets `resources/updated` for URIs another client subscribed to, and nothing clears a subscription whose client left. | `mcp/McpNotifier.java:118, 222-226` | code | **Fixed** (follow-up): subscriptions per `Mcp-Session-Id` (the relay sends its own), ending with the client's last stream |
| 15 | Low | **A stream whose start fails leaks.** `notifier.open` runs before `startEventStream`, and an `IOException` there (client already gone) never removes the stream. The watch then runs until `stop()`, which spins its full second. | `mcp/McpServer.java:482-484, 498-502` | code | **Fixed** (follow-up): a stream is registered only after its headers and first write |
| 16 | Low | **The per-stream queue is unbounded.** A client that stops reading grows it, and the pump blocks in `write` until `stop()`. | `mcp/McpNotifier.java:50` | code | **Fixed** (follow-up): 256 per stream; a client that stops reading is dropped |
| 17 | Low | **One idle `mcp-watch` thread leaks per `McpServer`.** The executor is never shut down, and each MCP enable makes a new server. | `mcp/McpNotifier.java:120`; `ui/WindowMcpSupport.java:59` | code | **Fixed** (follow-up): the watch executor lives from the first stream to the last, and `stop()` ends it |
| 18 | Low | **`stop()` busy-spins for up to a second.** It uses `onSpinWait` on a virtual thread, pinning a carrier, and always runs the full second with a zombie stream (15). | `mcp/McpServer.java:148-151` | code | **Fixed** (follow-up): `stop()` waits on a monitor |
| 19 | Low | **JSON-RPC edge cases.** A non-object body (string, `null`, empty) has no id, so it is answered 202 instead of -32600. An id with no method gets -32601 instead of -32600. `jsonrpc` is not checked. GET skips the `MCP-Protocol-Version` check. *(A posted response now gets 202, per 5.)* | `mcp/McpServer.java:239-274` | code | **Fixed** (follow-up): -32600 for each; GET checks the revision header |
| 20 | Low | **Error codes.** An unknown tool returns an `isError` result; the 2025-06-18 and 2025-11-25 specs list it as -32602. Legacy `resources/read` with no uri returns -32002 instead of -32602. | `mcp/McpTools.java` `callTool` default, `:123` | code | **Fixed** (follow-up): -32602 in both eras (every revision says so) |
| 21 | Low | **Review-thread paths are not confined.** `ReviewKeys.resolve` is `root.resolve(path)`. A crafted `.editora/reviews.json` (from a clone with reviews kept in the project, or written by an agent: it is not protected) can name `/dev/zero` or `../../x`. `list_review_comments` then reads it whole (OOM), and `outdated` is a yes/no oracle on files outside the project. | `review/ReviewKeys.java:31-34`; `ui/WindowMcpBridge.java:1426-1431` | code | **Fixed** (follow-up, decision taken): paths confined to the repository (links included), threads outside skipped, reads capped at 16 MB |
| 22 | Low | **A targeted `edit_buffer` inserts a raw `\r`.** It uses the un-normalised `replacement`, which breaks "the area never holds a `\r`". `served` then records text the buffer does not hold. | `ui/WindowMcpBridge.java:505, 511` | code | **Fixed** (follow-up): the replacement is normalised before matching; `served` agrees |
| 23 | Low | **The project's own executable config is writable.** `writeRefusal` protects only the config folder and VCS metadata. `<project>/.editora/` (server commands, shared run configurations, reviews) is writable, so in a trusted folder with edit approval off, one innocent Restart or Run executes what the agent wrote. Defence in depth: an agent can edit build scripts just as well. | `ui/McpAccess.java` `writeRefusal` | code | **Fixed** (follow-up, decision taken): any `.editora` folder is refused for MCP writes and AI Agent writes; reads stay |
| 24 | Low | **`writeRefusal` resolves real paths on the FX thread** for every local edit and save (PERF-01, Pauta 6.2.0). | `ui/WindowMcpBridge.java:1076, 1138` | code | **Fixed** (follow-up): the check runs on the MCP call thread; the FX step only checks nothing moved |
| 25 | Low | **`save_buffer` is never gated by edit approval.** It can save the user's own half-typed text, in any open file. This is by design, but undocumented. | `ui/WindowMcpBridge.java` `saveBuffer` | code | **Documented** (follow-up): `user-docs/guide/mcp.md` |
| 26 | Low | **Switching project keeps the old agent session.** Its cwd and fs confinement stay on the old project while context is labelled against the new one. | `ui/AgentCoordinator.java:625-627`; `agent/AcpClient.java:184` | code | **Fixed** (follow-up): the session ends when the window's project changes |
| 27 | Low | **With no project and no file, the agent's confinement is the home folder** (`~/.bashrc`, `~/.ssh/authorized_keys`), gated only by the agent's own permission prompt. Predates v0.29.0. | `ui/AgentCoordinator.java:906-917` | code | **Fixed** (follow-up, decision taken): a private, empty temporary folder per session, deleted when it ends |
| 28 | Low | **Revert's status counts files it did not revert** (read-only, refused, unchanged, deleted). `reverted` is never read. | `ui/DiffCoordinator.java:1838-1842` | code | **Fixed** (follow-up) |
| 29 | Low | **A refused or denied write is still recorded in the turn**, because it is recorded before the write. A refused new file is reported as "created, left for you to delete". | `ui/AgentCoordinator.java:1195, 1203-1206` | code | **Fixed** (follow-up): recorded only after the write succeeds |
| 30 | Low | **After an agent crash, the next process inherits `served`.** `onExit` nulls `client` but does not clear `served`, so a new process can overwrite a dirty buffer it never read. The write is undoable. | `ui/AgentCoordinator.java:1026-1035` (cf. `:1443`) | code | **Fixed** (follow-up): `onExit` clears `served` |
| 31 | Low | **The relay can linger after a cancel or EOF.** `l.stream` is set after `post` returns, so a cancel in between leaves an SSE stream parked until the editor stops. On EOF it waits up to 305 s for calls in flight. The legacy GET has no timeout. | `mcp/McpStdio.java:267, 509-513, 576` | code | **Fixed** (follow-up): a cancelled listen closes its late stream; EOF cancels calls in flight within 2 s; the GET ends with the relay |
| 32 | Low | **"Token refused" right after New Token.** The file rewrite is queued, and the relay re-reads once. The endpoint file is not written atomically, so a reader can see it half-written. | `mcp/McpServer.java:131-136, 631`; `mcp/McpStdio.java:360-365` | code | **Fixed** (follow-up): the file is replaced atomically; the old token works until the file names the new one; the relay retries a refused token briefly |
| 33 | Low | **The relay handles each stdin message on its own virtual thread**, so ordering is lost (subscribe then unsubscribe, or a cancel before its call). Harmless today. | `mcp/McpStdio.java:259` | code | **Fixed** (follow-up): one ordered lane for notifications and subscriptions; the server keeps a cancel that came before its call (2 s, per session) |
| 34 | Low | **The integrations cannot pass `--config-dir` / `--dev`.** `.mcp.json`, `hooks.json` and the Desktop `index.js` hard-code `["mcp"]` / `["hook"]`, so a dev or custom-config instance needs a hand-written `claude mcp add`. | `integrations/claude-code/editora/{.mcp.json,hooks/hooks.json}`; `integrations/claude-desktop/server/index.js:14` | code | **Fixed** (follow-up): `EDITORA_CONFIG_DIR` / `EDITORA_DEV`, passed by `.mcp.json` and the Desktop settings |
| 35 | Low | **Hook turn boundaries.** `SubagentStop` counts as `stop`, which ends the main turn early if subagents share the session id. An interrupted turn may get no `Stop`, so it merges with the next (uncertain). | `mcp/McpHook.java:86` | code | **Fixed** (follow-up): `SubagentStop` ends nothing; `UserPromptSubmit` (async) ends a turn left open |
| 36 | Low | **`McpHook`'s HttpClient has no `NO_PROXY`.** A user who overrides `http.nonProxyHosts` sends the token to the proxy. | `mcp/McpHook.java:43` (cf. `McpStdio.java:793`) | code | **Fixed** (follow-up) |
| 37 | Low | **Agent turns can hold a lot of heap**: up to 16 MB of before-text per file per turn, times 20 turns, plus the reviewed map. | `ui/AgentChangeSets.java` | code | **Fixed** (follow-up): a 32 Mi-char budget, oldest turns dropped first |
| 38 | Low | **The Desktop wrapper has no `'error'` handler on `child.stdin`**, so an EPIPE after the child dies prints a stack trace. | `integrations/claude-desktop/server/index.js:21, 39` | code | **Fixed** (follow-up) |
| 39 | Low | **IDE WebSocket hygiene.** There is no Origin check on the upgrade (not exploitable: a browser cannot send the auth header). `close()` sends 1001 but never closes the sockets. The handshake has no read timeout, and each connection and request gets an unbounded thread. A 64-bit frame length with the top bit set passes the size cap. | `mcp/ide/WebSocketServer.java:78-133, 201-226, 260-271`; `mcp/ide/ClaudeIdeServer.java:276-289` | code | **Fixed** (follow-up): Origin, socket close, a 10 s handshake timeout, 16 connections, 8 requests each, the negative length |
| 40 | Low | **The IDE `initialize` echoes any `protocolVersion`.** | `mcp/ide/ClaudeIdeServer.java:297-298` | code | **Fixed** (follow-up): negotiated against the versions it speaks |
| 41 | Low | **The IDE trial can start after its window closed.** If the window closes while `claude-ide-start` runs, the `runLater` still assigns the server to the closed window, and the lock file and server live until the JVM exits. | `ui/WindowMcpSupport.java:115-127, 222-229, 286-287` | code | **Fixed** (follow-up): a late start for a closed window is stopped and its lock file removed |
| 42 | Low | **New Token does not drop streams opened with the old token.** They carry URIs only, never contents. | `mcp/McpServer.java:131-136` | code | **Fixed** (follow-up) |
| 43 | Low | **The proposal editor costs too much on a big file.** `ProposalPane` always loads the whole proposed text into a `TextArea`, and its listener compares the whole text twice per keystroke, on the FX thread. | `ui/ProposalPane.java:115-143` | code | **Fixed** (follow-up): the editor is filled when shown and compared on Accept only |

### Unverifiable 2026-07-28 behaviour

There is no published text of the modern revision to check these against; they are as the code's comments describe
them:
- 404 for an unknown method.
- Error codes -32020, -32021 and -32022, with their `data` shapes.
- -32602 for a missing resource.
- `resultType`, `ttlMs`, `cacheScope` and `server/discover`.
- The acknowledgement agreeing to `toolsListChanged` and `promptsListChanged`, which the capabilities do not
  advertise.
- `tasks/update`.
- A modern `resources/subscribe` going into the legacy set, where it has no effect on the modern stream.

Re-check them when the revision is published.

## Architecture verdict

The transport is sound: loopback-only binding, a bearer token kept out of argv and env, Origin refused, owner-only
files, and stale files reaped. The approval layer is the right shape: proposals tied to a buffer version, a
question that defaults to Don't Run, and FxCall's cancel-if-not-started.

Three things were missing, and this PR adds them:
- **A list of what an agent must never toggle** (1), kept next to `commandRefusal`. A test checks every id is a
  registered command.
- **A point of no return.** Cancellation was an interrupt with no commit point, so three different races (3, 4, 5)
  each gave a wrong answer. `McpCall` gives every cancellable call one, and FxCall honours an interrupted caller.
- **A lifecycle for things that outlive their owner.** A starting agent session (2) and a pending proposal (6) were
  both orphaned by a closing window or a New Session.

Remaining design debt:
- **The resource watch.** It is one global set with no sessions, an unbounded queue per stream, a thread per server
  instance, and a busy-spin on stop (14–18). Those findings are one refactor: per-stream subscriptions, a bounded
  queue, and a watch owned by the server.
- **Encryption.** It is checked tool by tool (7, 8 were the gaps). A single "sensitive buffer" accessor on the
  bridge (text, selection, lines) would make the next tool safe by default.

## Test gaps closed by this PR

- An agent turning off approval: `McpCommandApprovalFxTest`.
- A session given up while it starts, and the trust prompt: `AgentCoordinatorSessionFxTest`.
- Cancel after Accept, a cancelled plain call, and a task whose work throws an Error: `McpTasksTest`.
- An interrupted FxCall caller: `FxCallTest`.
- The window closing with a proposal pending, and a decision at the deadline: `McpProposeEditFxTest`.
- An encrypted buffer in `todo_scan` and `get_selection`: `McpReadToolsFxTest`.
- The Git status watch rate: `McpResourcesTest`.
- A hook input larger than 1 MiB: `McpHookTest`.
- Reverting an older turn: `AgentChangeSetsTest`.

## Test gaps still open

The follow-up closes all three below: `McpNotifierTest` and `McpServerEdgesTest` (14–18), `McpBridgeWritesFxTest`,
`ReviewKeysTest` and `McpReviewToolsFxTest` (21, 22), `AgentCoordinatorSessionFxTest` (26), and `McpStdioTest` (31, 32).
The 2026-07-28 behaviour above is still unverifiable.


- No test covers a legacy GET disconnect removing its stream, or the watch stopping after the last stream (14–17).
- No test covers CRLF in `new_text` (22), review threads whose path escapes the repository (21), or a project
  switch with a live agent session (26).
- No relay test covers stdin EOF with calls in flight, or New Token racing a call (31, 32).

## Decisions for adl

The follow-up took a default for 21, 23 and 27 (below, marked **Taken**); each can be reversed. 11 is still open.

- **Revert and your own edits (11).** Keeping each file's after-text at turn end (more heap, see 37) would let
  revert refuse, or merge, when the file changed since the turn. Today it only warns about later turns.
- **Project `.editora/` (23). Taken:** agents may not write any `.editora` folder, through MCP or the AI Agent. It
  holds server commands and run configurations that Editora executes. Reads stay allowed.
- **Review paths (21). Taken:** `ReviewKeys.resolve` is confined to the repository (`resolveWithin` follows links),
  threads that point outside it are skipped, and a thread's file is read only if it is a regular file of at most
  16 MB.
- **Agent home-folder fallback (27). Taken:** with no project and no file, the agent starts in a private, empty
  temporary folder per session, deleted when the session ends. Refusing to start was the alternative.
