# ADE correctness review (2026-12-08)

Scope: `git diff origin/master...origin/feat/ade -- src/main` at `origin/feat/ade` (after #2163, #2167, #2168, #2169).
Line numbers are those of that commit. Every finding below was confirmed by reading its code path; the fixed ones
also have a regression test that fails before the fix.

Focus areas: threading, lifecycle (listeners, sessions, leases), `SessionCatalog` consistency between the IDE and the
ADE, the quit rule and `ade-state.json`, fs rules and trust for windowless chats, `ProjectServicesRegistry` leases,
shared language servers, and nulls NullAway was told to ignore.

## Summary

| Id | Severity | Where | Fixed here |
| --- | --- | --- | --- |
| R1 | High | `AgentSession.resume` | yes |
| H1 | High | `AdeSessions` cached IDE chats | yes |
| H2 | High | `AdeSessions.open` / `send` after a failed resume | yes |
| S1 | Medium | `AdeSessions.open` with the agent switched off | yes |
| M1 | Medium | `AdeSessions` given-up turns | yes |
| M2 | Medium | `AdeSessions` composer busy for IDE chats | yes |
| L1–L13 | Low | below | no (L1–L11 and L13 fixed by #2192; L12 left on purpose) |
| O1–O6 | Medium/Low | files owned by running sessions | no (O2–O4 fixed by #2172; O1 by #2180; O5, O6 by #2192) |

## High

### R1. A chat with no folder resumes in the app's working directory, with no trust asked

- **Where:** `ui/AgentSession.java:351,359-361`; reached from `ui/AdeSessions.java:548-551` and from IDE chats that
  `AgentOpsHost.rememberInCatalog` (`AgentOpsHost.java:438`) stores with folder `""`.
- **Scenario:** a chat ran in a private folder (no project). Its record keeps `projectFolder = ""`. Opening it in
  the ADE builds `Entry(acp, "", …)` and calls `resume`. `Path.of("")` is not a private folder by name, so the agent
  starts with `cwd = ""`. The ADE's trust check is skipped (`folder == null`). For an in-process agent (the Editora
  Agent, the Claude CLI wrapper) `fsRoot = ""` resolves against the JVM's working directory: the home folder or `/`
  when Editora was started from the desktop. The agent may then read and write there. A process agent fails at the
  `chdir` instead. This undoes finding 27 of the agent review ("never the home folder").
- **Fix (done):** `resume` treats a blank cwd as "no folder" and resumes in a new private folder. #2172 (the Chats
  list on the catalog) made the same fix at the same line; the merge keeps one null-safe check.
- **Test:** `AdeSessionsFxTest.aChatWithNoFolderResumesInANewPrivateFolder`.

### H1. A chat shown from an IDE window keeps receiving prompts after the window moved on

- **Where:** `ui/AdeSessions.java:413-435` (`show`, `ideChat`), `523-533` (`open`), `670-673` (`send`).
- **Scenario:** the ADE shows IDE chat X from the window's `AgentCoordinator` and caches it in `chats`. Nothing
  re-checks it: `liveIdeChat` runs once. In the IDE, New Session (or a resume from the Chats list) reuses the same
  `AgentSession` for another chat. The ADE still lists and titles X, but shows the new chat's transcript, and a prompt
  typed for X goes through `ide.sendPrompt` into the new chat (which the IDE then records as a new catalog record).
  After the IDE window closes, X stays mapped to the dead coordinator: Open never resumes it in the ADE, and Send calls
  a shut-down coordinator.
- **Fix (done):** `AdeSessions.current(record)` drops a cached IDE chat once that window no longer runs the record's
  agent session live, then looks again (`show`, `open`). `send` checks the same and keeps the prompt in the composer
  instead of sending it to whatever the window runs now.
- **Test:** `AdeSessionsFxTest.anIdeChatTheWindowNoLongerRunsGetsNoPromptFromTheAde`.

### H2. After a failed or declined resume, Open does nothing and the next prompt replaces the chat's agent session

- **Where:** `ui/AdeSessions.java:524-533`, `543-547`, `554-561`, `683-699`, `976`.
- **Scenario:** `open` puts the chat in `chats` before it resumes. The resume fails (agent missing, offline) or the
  folder trust is declined, and the chat keeps a dead session. Every later Open finds it and only shows it again: it
  never retries. A prompt then runs `ensureSession`, which opens a brand-new ACP session with no history, and
  `remember` overwrites the record's `acpSessionId`. The catalog loses its link to the conversation.
- **Fix (done):** `needsResume(chat, record)`: a chat made here whose record has an agent session, whose agent is
  gone and which is not starting, resumes on Open (in the same chat), and a prompt sent to it opens it (resuming) and
  waits in the composer rather than starting a new session.
- **Test:** `AdeSessionsFxTest.aFailedResumeIsTriedAgainAndNeverReplacedByANewSession`.

## Medium

### S1. Opening a chat starts its agent even with the AI Agent switched off

- **Where:** `ui/AdeSessions.java:521-562` (`open`). `send` checks `isAiEnabled() && isAgentSupport()` (677), the IDE
  checks `AgentCoordinator.enabled()` (421); `open` checked neither.
- **Scenario:** AI or the agent is switched off in Settings. Opening a chat that ran before (its Open button, Enter,
  the Open command) resumes it: an agent process starts, and for a cloud agent the history is sent.
- **Fix (done):** `open` says the agent is off and starts nothing, as `send` does.
- **Test:** `AdeSessionsFxTest.openingAChatStartsNoAgentWhileTheAgentIsSwitchedOff`.

### M1. Archiving, deleting or closing a working chat records it as FAILED and unread, and hides Undo

- **Where:** `ui/AdeSessions.java:305-330` (`dispose`), `798-806` (`archive`), `831-834` (`delete`), `700-724`
  (the turn's completion), `955-967` (`activity`).
- **Scenario:** `AgentSession.dispose` → `AcpClient.dispose` fails the pending prompt with
  `IOException("Agent disposed")` (`AcpClient.java:493`), which is not `Abandoned`. The send completion then adds a
  Failure entry, says "failed: Agent disposed" in the echo area (dropping the archive's Undo link) and writes
  FAILED + unread. On a window close, `dispose` also queued IDLE and then, through `place.activity` while the chat
  was still in `chats`, WORKING after it; the completion then wrote FAILED. Reopening the ADE shows the chat FAILED.
- **Fix (done):** a completion for a chat no longer in `chats` is a given-up turn, handled like `Abandoned` (IDLE, no
  echo, no Failure). `dispose` empties `chats` before it stops the agents, so `activity` finds nothing.
- **Test:** `AdeSessionsFxTest.archivingAWorkingChatLeavesItIdleWithUndo`.

### M2. The composer's Send/Stop never follows a chat an IDE window runs

- **Where:** `ui/AdeSessions.java:454` (`showChat`), `938-944` (`busyChanged`); `AdeComposer.java:102-105`.
- **Scenario:** for an IDE chat, `composer.setBusy` ran only in `showChat`; `busyChanged` reaches the ADE's own
  sessions only. Shown during an IDE turn, the composer stays on Stop after it ends, and Enter is swallowed. Shown idle
  and sent from the ADE, it stays on Send, and a second Enter calls `sendPrompt` mid-turn: two prompts on one ACP
  session.
- **Fix (done):** the shown chat's transcript is followed with a `TranscriptView` that sets the composer on each
  `Busy` event; it is detached when another chat is shown and on dispose.
- **Test:** `AdeSessionsFxTest.theComposerFollowsTheTurnsOfAnIdeChat`.

## Low (not fixed here)

All thirteen were checked again on `feat/ade` after #2182 and all still applied. #2192 fixed each one; every fix
has a regression test that fails before it. L12 is left on purpose.

| Id | Status | Test |
| --- | --- | --- |
| L1 | Fixed in #2192: `send` says the session is still working and sends nothing while the chat's turn runs | `AdeSessionsFxTest.aRetryWhileATurnRunsSendsNoSecondPrompt` |
| L2 | Fixed in #2192: a chat the filter hides stays shown and is selected again when the list shows it; only a chat gone from the catalog clears the middle column | `AdeSessionListFxTest.aFilterThatHidesTheShownChatKeepsItAndClearingTheFilterSelectsItAgain` |
| L3 | Fixed in #2192 by refusing: the ADE does not archive or delete a chat an IDE window's panel runs, and says to start a new chat there first. Stopping the IDE's agent from the ADE would end a chat in another window without asking | `AdeSessionsFxTest.aChatAnIdeWindowRunsIsNotArchivedOrDeletedFromTheAde` |
| L4 | Fixed in #2192: an untitled chat is stored with `""`, and the first prompt titles any blank title | `AdeSessionsFxTest.aChatStartedWithNoPromptIsStoredUntitledAndNamedByItsFirstPrompt` |
| L5 | Fixed in #2192: the dialog names the path under the box and Start waits; the result converter refuses it too | `AdeSessionsFxTest.aTypedPathThatIsNotAFolderStartsNoChat` |
| L6 | Fixed in #2192: a request with no card yet keeps the time this view learned of it, and a chord within the grace period from then is no answer | `AdeTranscriptFxTest.aCommandAnswersTheOldestRequestEvenWhenItsCardIsOffScreen` |
| L7 | Fixed in #2192: `AdeSessions` reads the window's project (`AdeController::project`) each time | `AdeSessionsFxTest.newSessionOffersTheProjectTheWindowWasRefocusedOn` |
| L8 | Fixed in #2192: a token per scheduled close, bumped by every acquire and schedule, checked in `idleClose` | `ProjectServicesRegistryTest.aCloseCancelledTooLateNeverClosesTheSetBeforeItsOwnIdleTime` |
| L9 | Fixed in #2192: `Lease.services()` throws once the lease is released | `ProjectServicesRegistryTest.aReleasedLeaseHandsOutNoServices` |
| L10 | Fixed in #2192: `dispose` drops the queued agent updates. The queued runnables stay: each checks the session id, and a start's completion must still run | `AgentInboxFxTest.aNewSessionNeverShowsTheOldReplysTailThatWasStillQueued` |
| L11 | Fixed in #2192: `Busy(false)` is added before the permissions are cancelled | `AgentInboxFxTest.aPermissionCancelledAsTheTurnEndsReportsNoWorkAfterIt` |
| L12 | Left on purpose: still no caller in `src/main`, but it is the tests' way to run a second chat on a window's place (`AgentTwoSessionsFxTest`, and since #2189 `AgentChangeSetsPerChatFxTest` and `AdeDiffPaneFxTest`). Its Javadoc says "only tests" | None |
| L13 | Fixed in #2192: `WindowManager.onWindowClosed` tells the ADE, which drops the chats shown from that window and shows the chat as it now is | `AdeSessionsFxTest.closingTheIdeWindowLetsGoOfTheChatTheAdeShowedFromIt` |

The findings as first written:

- **L1. Retry sends while a turn runs.** `AdeSessions.java:711` — the Failure card's Retry calls `send` directly,
  past the composer's busy guard. Retry on an old failure during a running turn sends a second concurrent prompt.
  Fix: `send` returns while the chat's turn is running.
- **L2. Filtering empties the middle column.** `AdeSessionList.java:227-244` — when the filter or "Show archived"
  hides the shown chat, `refill` reports `selected(null)` and the ADE shows the empty state; clearing the filter does
  not bring the chat back. Fix: only a removal from the catalog clears the selection.
- **L3. Archiving or deleting an IDE-run chat leaves its agent running.** `AdeSessions.java:798-806, 831-834` —
  `chat.session` is null for an IDE chat, so "Archive ends the chat's agent" does not hold; after a delete the IDE chat
  runs on with no record. Fix: stop the IDE window's turn/session, or refuse with a message.
- **L4. "Untitled" is stored in the catalog in the current language.** `AdeSessions.java:613, 696` — `start` stores
  `tr("ade.session.untitled")`, and `send` retitles only when the title equals the current-language string. After a
  language switch untitled chats are never retitled; a chat the user named "New session" is retitled. Fix: store
  `""` (`titleOf` already shows blank as untitled).
- **L5. A mistyped folder becomes a private folder.** `AdeNewSessionDialog.java:128-137` — a path that is not a
  folder gives `null`, and the chat starts in a private folder without a word. Fix: refuse in the dialog.
- **L6. Allow/Reject chords can skip the card's grace period.** `AdeTranscript.java:615-622` — with the card not
  built yet (the request arrived this pulse, or the chat was just switched to), `answerPermission` settles in the
  model directly, past `armed()`.
- **L7. New Session's folders go stale after a refocus.** `AdeController.java:217-221` vs `AdeSessions.java:136, 643`
  — `focus(project)` moves the window's project, but `AdeSessions.project` is fixed at construction.
- **L8. A stale idle-close task closes a set early.** `ProjectServicesRegistry.java:183-207` — release schedules task
  A; an acquire cancels it while A is already waiting for the lock; a second release schedules B; A then runs, finds
  no lease and closes the set at once instead of after `IDLE_CLOSE`. Only the timing is wrong (the next acquire builds
  a new set). Fix: a token per scheduled close, checked in `idleClose`.
- **L9. A released lease still hands out services.** `ProjectServicesRegistry.Lease.services()` (55) — after
  `close()` it returns the set, which another holder may keep alive or which may be closed. Fix: throw once released.
- **L10. A new chat's empty transcript can show the old reply's tail.** `AgentSession.java:1079-1107` — `dispose`
  leaves `inbox` as it is; a drain already scheduled applies the old agent's chunks after New Session's `clear`.
  Already in master's coordinator. Fix: `inbox.clear()` in `dispose`.
- **L11. A cancelled permission sets "working" after the turn ended.** `AgentSession.java:239-242, 1039-1041` —
  `busy(false)` cancels permissions before it adds `Busy(false)`, so the answer callback still sees a busy transcript
  and reports "working". Master flipped busy first. The IDE hides it (its `sendPrompt` completion clears activity
  after); a place without that keeps "working". Fix: add `Busy(false)` before `cancelPermissions()`.
- **L12. Dead code.** `AgentCoordinator.java:315, 341-345, 1580-1583` — `others` and `startSession()` have no caller
  in `src/main`; the `others` loop in `shutdown` never runs.
- **L13. A shown IDE chat keeps a closed window reachable until another chat is shown.** The ADE's `AdeTranscript`
  stays attached to the closed window's `TranscriptModel` (and through the panel's view, its scene) until the user
  switches chat. H1's fix drops the cached chat on the next show/open/send, not at the close.

## Checked, no bug found

- **Catalog threading.** Every catalog write goes through `SharedConfig.sessionCatalog(task)`, one ordered chain;
  every observer callback reaches the ADE through `Platform.runLater`, and `listed` checks `disposed`. Snapshots land
  in order. A catalog that opens after the ADE closed is ignored.
- **Quit rule.** `quitsWhenWindowCloses` and implicit exit agree for each row of docs/ade-launch.md. `ade-state.json`
  is saved on close and on every quit path (`confirmAndDisposeAllWindows`, the app-menu quit, the ADE's own Quit with
  no IDE window). Quit ending running ADE chats without asking is documented (ade-sessions.md).
- **fs rules for windowless chats.** `AcpClient` checks every read and write against `fsRoot` and the config dir
  (`AdeChatPlace.writeProtectedDir`); the Claude CLI path refuses the config dir, VCS metadata and `.editora`. The ADE
  asks trust before a start, a send and a resume (except R1's blank folder, fixed).
- **Local History.** `AdeHistoryRecorder` files under the same key (`PathKeys.normalizedKey`) and bucket rules as
  `HistoryCoordinator`, skips encrypted and remote files, and answers `false` when the index save fails.
- **Leases.** Double release is a no-op; a window releases its lease after its Git coordinator stops; `closeAll` at
  quit and in `App.stop` is idempotent. Git: the window's coordinator reads `service()` each time, so nothing keeps
  the window's own service after `adoptProjectServices`.
- **Shared language servers.** A manager leaves a shared server (`leaveShared`) while another client is attached;
  the last one disposes it. An idle close racing a re-acquire builds a second manager that joins or replaces the
  server through the existing "died in between" path.
- **NullAway.** The diff has no `castToNonNull` or `@SuppressWarnings("NullAway")`; each `requireNonNull` on
  `Chat.session` is safe by construction (a chat has a session or an IDE coordinator).

## For the owning session

These are in files the sessions running beside this review own. Not changed here.

### IDE Chats list → catalog (`AgentSessionsSidebar`, `AgentOpsHost`, the IDE resume path)

- **O1 (Medium, fixed by #2180). The IDE can resume a chat the ADE runs: two agents on one ACP session.** `AdeSessions.java:977-979`
  writes ADE chats into `agent-sessions.json` on purpose, and `AgentCoordinator.resumeSession` (1017-1040) checks only
  its own session. There is no reverse of `WindowManager.liveIdeChat`. Resuming a live ADE chat from the IDE's Chats
  list starts a second agent process on the same session (for Claude Code, two writers on one session log), and each
  window shows a different transcript. Fix: a `WindowManager.liveAdeChat(acpId)`; the IDE shows that chat or refuses.
- **O2 (Low, fixed by #2172). Moving a chat to a worktree does not move its record.** `AgentOpsHost.java:440-443` — the found record
  only gets `withUpdatedAt`; it keeps the old project folder, so the ADE lists it there and, with no IDE window running
  it, resumes it in the main checkout. Fix: when the `cwd` differs (and is not private), set the worktree.
- **O3 (Low, fixed by #2172). An IDE delete or rename never reaches the catalog.** `AgentOpsHost.java:411-419` — `forgetSession` and
  `renameSession` change only `agent-sessions.json`. A chat deleted in the IDE stays in the ADE and resumes there. Fix:
  mirror both onto the catalog chain.
- **O4 (Low, fixed by #2172). IDE chats in a private folder are stored with folder `""`.** `AgentOpsHost.java:438`. R1 makes their
  resume safe; the Chats list should keep showing them as "No project", not as a folder.

### M2 steps 3–6 (windowless writer, MCP bridge, harness)

- **O5 (Low, fixed by #2192). Windowless diagnostics are keyed by the path as given.** `ProjectDiagnostics.java` keys by
  `toAbsolutePath().normalize()`, while the set's root is the real path (`ProjectServicesRegistry.key`). A tool that
  asks with a symlinked path misses diagnostics the server reported for the real one. Fix: key by the real path, or
  map through the set's root. Done: `ProjectDiagnostics` keys by the real path (a missing file by its real folder),
  on both the report and the lookup. Test: `ProjectDiagnosticsTest`.
- **O6 (Low, fixed by #2192). L8 and L9 above** are in `com.editora.project`; both are fixed there.

### M4 Plan/Tasks (the ADE side-pane host)

Nothing found in that area.
