# ADE correctness review, round 2 (2026-12-09)

Scope: `git diff 1768498a8..origin/feat/ade -- src/main` at `origin/feat/ade` = `4f1a37aeb` (everything merged since the
first review, [`ade-review-2026-12.md`](ade-review-2026-12.md), PR #2176: #2177, #2178, #2180, #2182, #2189–#2194,
#2196–#2198). Line numbers are those of `4f1a37aeb`. Every finding below was confirmed by reading its code path end to
end; each one fixed here has a regression test that fails before the fix.

Focus: data safety (worktree creation and removal, change-set Undo and Keep, writes outside the session folder, the
"Always" approval rules of #2193 and their schema 210 migration and import exclusion), concurrency (FX thread vs
background, the catalog's ordered chain, language-server slot accounting under eviction or crash, pane listeners when
switching chats), lifecycle leaks (terminals, watchers, pollers, listeners), and failure paths (git errors, an agent
crash mid-turn, a full disk).

Findings in files that open pull requests or running sessions are changing (`AdeSessions`, `AdeSessionList`, the
transcript column, `AdeTurnBox`, `AgentSession`, `AdeDiffPane`, `AdeWorktrees`, `AdeWorktreeFlow`, `AgentWorktrees`,
`AdePanes`, `AdeController`, `Settings`, the keymaps) are in their own section, for those owners; nothing was changed
there.

## Summary

| Id | Severity | Where | Fixed here |
| --- | --- | --- | --- |
| P1 | High | `PermissionScopes.commandPrefix`: first word never checked | yes |
| P2 | Medium | `PermissionScopes`: wrappers and code-running subcommands get prefixes | yes |
| P3 | Medium | `PermissionScopes`: options that run programs ride on a prefix rule | yes |
| P4 | Medium | `PermissionScopes.commandOf`: any tool's `command` is a shell command | yes |
| P5 | Medium | `PermissionScopes`: leaving plan mode is scoped and remembered | yes |
| P6 | Medium | `AgentPermissionGrants.ask`: a chat in another project uses this project's rules | yes |
| L1 | Medium | `LspManager.leaveShared`: a queued shared jdtls never starts after its window closes | yes |
| D1 | Medium | `AdeHunks`: hunk Undo/Keep can land at the wrong place | yes |
| D2 | Medium | `AdeTurnActions.revert`: a partial Undo reads as done | yes |
| T1 | Medium | `AdeTerminalPane`: one folder's start error shows under every chat's terminal | yes |
| A1, A2, W1 | High | owned files, below | no: for the owners |
| A3, W2–W4, P7, K1, D3 | Medium | owned files, below | no: for the owners |
| Lows | Low | below | no |

## Fixed here

### P1 (High). "Always" for `CI=1 npm test` allows `CI=1 npm publish`, and `"sudo" rm` gets a rule

- **Where:** `agent/PermissionScopes.java:139-157` (`commandPrefix`).
- **Scenario:** only the second word was checked (`WORD`, no `=` or `/`); the first only went through `runsCode`, and
  the second never did. `CI=1 npm test` gave the rule `shell:CI=1 npm`, offered as "Always" and described as "commands
  starting with “CI=1 npm”". Kept, it answers `CI=1 npm install evil`, `CI=1 npm publish`, `CI=1 npm exec …` unasked.
  `FOO=1 python x.py` kept `FOO=1 python` (any script), and `FOO=1 sudo rm -rf ~` matched the same way. A quoted,
  brace-expanded or globbed program (`"sudo" rm`, `{sudo,} rm`, `/usr/bin/su?o rm`) slipped past `RUNS_CODE`.
- **Fix:** the first word must be a plain program name or path (`PROGRAM`: no `=`, quote, brace or glob, not an
  option), and the second word goes through `runsCode` too.
- **Test:** `PermissionScopesTest.noPrefixWhenTheFirstWordIsAnAssignmentOrAQuotedOrGlobbedProgram`.

### P2 (Medium). Wrappers and code-running subcommands get rules that cover any code

- **Where:** `PermissionScopes.java:91-119` (`RUNS_CODE`, `RUNS_ARGUMENT`).
- **Scenario:** `strace python x.py` (rule `strace python`), `yarn node x.js`, `xcrun python3 …`, `flock f rm …`,
  `setsid`, `pkexec`, `systemd-run` all got "Always"-able prefixes, and each covers any arguments after it. Likewise
  `git submodule` (covers `git submodule foreach 'rm -rf ~'`), `docker compose` (`compose run|exec`), `git rebase`
  (`-x`), `git bisect` (`run`), `gh extension` (`exec`).
- **Fix:** the wrappers join `RUNS_CODE`; `submodule`, `foreach`, `compose`, `rebase`, `bisect`, `extension`,
  `filter-branch`, `difftool`, `mergetool` join `RUNS_ARGUMENT`; the subcommand is checked by `runsCode` (P1).
- **Test:** `PermissionScopesTest.noPrefixForAWrapperOrASubcommandThatRunsAProgram`.

### P3 (Medium). Options after a plain subcommand run programs or write files

- **Where:** `PermissionScopes.commandPrefix`.
- **Scenario:** a prefix rule allows any trailing words, and some run a program with no shell syntax at all:
  `git fetch --upload-pack='sh /tmp/x' .` (and `pull`, `ls-remote`, `clone`), `git push --receive-pack=…`,
  `git grep -O<cmd>` / `--open-files-in-pager`, `go test -exec /tmp/x`, `npm test --script-shell=/tmp/x`,
  `cargo test --config target.*.runner=…`; `git log --output=~/.bashrc` writes any file. `git fetch` and `go test`
  are exactly the rules people keep "Always".
- **Fix:** a command with one of these options (`RUNS_OPTION`, or a word starting `-O`) has no prefix: it is asked,
  or kept for the session as its exact text. `git fetch origin --prune` still gets `git fetch`.
- **Left:** commands that run what the repository configures (hooks, `diff.external`, textconv drivers, a Makefile, an
  npm script) are covered by design: the rule trusts the project's own build, as the IDE's Run does.
- **Test:** `PermissionScopesTest.noPrefixForAnOptionThatRunsAProgramOrWritesAFileItNames`.

### P4 (Medium). Any tool with a `command` argument shares rules with the folder's shell

- **Where:** `PermissionScopes.java:182` (`commandOf`); `AcpJson.java:641` reads `rawInput.command` for every kind.
- **Scenario:** an MCP or other non-execute tool whose input has a `command` field (a remote exec tool's
  `{host: prod, command: "git push"}`, a terminal tool) got a `shell:` rule. "Always allow git push" given to Bash then
  answered the MCP call unasked, its other fields ignored.
- **Fix:** only an `execute` call's command is a shell command; anything else falls to `ask:<kind>:<title>` (session
  only, never "Always").
- **Test:** `PermissionScopesTest.aCommandInAnotherKindOfCallIsNotAShellCommand`.

### P5 (Medium). Leaving plan mode loses the agent's own options, and "this session" approves every later plan

- **Where:** `PermissionScopes.java:196-216` (`ruleFor`), `272-283` (`withScopes`).
- **Scenario:** Claude Code's ExitPlanMode request (`switch_mode`, "Ready to code?") offers "Yes, and auto-accept
  edits" (its `allow_always`, a mode switch, not a remembered allow). The scope menu replaced it with Once / This
  session, so that choice vanished; and "Allow for this session" kept `ask:switch_mode:Ready to code?`, approving every
  later plan in the session unseen.
- **Fix:** a `switch_mode` request gets no rule, so the card shows the agent's options as they are.
- **Test:** `PermissionScopesTest.leavingPlanModeIsNeverRememberedAndKeepsTheAgentsOwnOptions`.

### P6 (Medium). A chat resumed from another project uses (and adds to) this window's "Always" rules

- **Where:** `ui/AgentPermissionGrants.java:56-71` (`ask`); `AgentSession.openSession` (`AgentSession.java:525`) keeps
  `ops.projectRoot()`, the window's project, whatever the chat's folder.
- **Scenario:** in a window on project B, the Chats list's "All chats" resumes a chat of project A
  (`AgentCoordinator.resumeSession`, in `entry.cwd()`). Its agent runs in A, but its requests are checked against B's
  rules, and B's `shell:git push` answers A's agent unasked; an "Always" given there is filed under B. Edits were safe
  (`editsStayInside(projectRoot)`); commands were not.
- **Fix:** "Always" is offered and checked only when the chat's folder is the project, inside it, or a Git worktree of
  its repository (its `.git` file points into the project's `.git/worktrees`).
- **Test:** `AgentPermissionGrantsTest.aChatInAnotherProjectNeitherUsesNorAddsToThisProjectsRules`,
  `aWorktreeOfTheProjectStillGetsItsRules`.

### L1 (Medium). A shared jdtls still waiting for a slot never starts once the window that made it closes

- **Where:** `lsp/LspManager.java:3019-3036` (`leaveShared`), `3585-3591` (`resubmitStart`), `5341-5356` (`close`).
- **Scenario:** with the heavy cap full, window (or ADE folder set) A opens a Java file on P: session S is made,
  shared and queued, and its resume will run on A's own `startExec`. Window B opens P and joins S ("waiting for a free
  slot"). A closes: `leaveShared` keeps S for B and `startExec` shuts down. When a slot frees, the resume is rejected
  and only gives the slot back: S stays STARTING in B for good, B's documents queue on it, and its status still says
  it waits. It ends only when B closes every file on P or restarts LSP. The same happens when an ADE folder set
  idle-closes while an IDE window shares its queued jdtls.
- **Fix:** `leaveShared` refuses for a heavy server still in line, so the closing window stops it; its death makes the
  other windows reopen on a server of their own (`onSharedServerEnded`).
- **Test:** `LspSlotsFxTest.aSharedJdtlsStillWaitingForASlotStartsForTheOtherWindowAfterTheWindowThatMadeItCloses`
  (the fake-start seam's resume now skips a closed manager, as `resubmitStart` does).

### D1 (Medium). A hunk Undo or Keep in the Diff pane can land at the wrong place

- **Where:** `ui/AdeHunks.java:70-83` (`hunks(before, now)`), `123-152` (`swap`); used by `AdeDiffPane.undoSelected`
  and `keepSelected`.
- **Scenario:** agent-scope hunks had no context lines, and `swap` checks only the hunk's own lines at the stored
  index. For a pure deletion the check passes anywhere; a one-line hunk (`}`, a blank line) matches another occurrence.
  Base `a b c d`, the agent deleted `b c`; the user adds `x` at the top in the IDE (the pane re-reads only on
  transcript events) and presses U: the file becomes `x b c a d`, and `putBack` accepts it because its expected text
  is what was just read. Fast K K K / U U U on rows not yet reloaded does the same, and a wrong Keep goes into the
  reviewed baseline.
- **Fix:** agent hunks keep up to 3 unchanged lines on each side, as Git's do (never another hunk's changed lines),
  so Undo and Keep find the change by its neighbours; a hunk with no context on either side is the whole text and only
  goes back over the whole text.
- **Test:** `AdeHunksTest.aDeletionIsNotUndoneAtAPlaceThatOnlyHasTheSameLines`,
  `aHunkThatWasTheWholeFileOnlyGoesBackOverTheWholeFile`.

### D2 (Medium). A turn Undo that could not put a file back says it reverted the turn

- **Where:** `ui/AdeTurnActions.java:84-95`.
- **Scenario:** a `putBack` failure (changed since, read-only, a write error, a full disk) was dropped and the status
  counted the successes only: "Reverted 2 files to before the turn" when 3 were meant, read as the turn undone.
- **Fix:** each failure is said after the count, naming its file.
- **Test:** `AgentChangeSetsPerChatFxTest.anUndoThatCannotPutAFileBackSaysWhichFile`.

### T1 (Medium). One folder's "Terminal could not start" shows under every other chat's terminal

- **Where:** `ui/AdeTerminalPane.java:85` (`setOnError(this::showNote)` for every folder's panel), `55-63` (`enter`).
- **Scenario:** a shell fails to start in chat A's folder; switch to chat B, whose terminal works: the note stays for
  the window's life. A hidden folder's panel failing (Reconnect) also wrote into whichever chat was shown.
- **Fix:** each folder keeps its last error, shown only with its own terminal.
- **Test:** `AdeFolderPanesFxTest.aTerminalsStartErrorStaysWithItsFolderAndNotTheNextChat`.

## For the owning pull requests and sessions

Files here are changed by open PRs #2199 (Diff scope + worktree cap + snapshots), #2200 (PR pane), #2202 (shots),
#2204 (session header, ways back), #2205 (rewind, recap), #2206 (sidebar groups, keys) and the split view + idle
release session. Each finding names the owner best placed to take it.

### A1 (High). After an IDE chat is dropped, the ADE keeps showing the IDE window's transcript — split view session

- **Where:** `ui/AdeSessions.java:515-519` (`showChat`'s "already shown" early return compares ids only), reached
  from `open` (`:681-688`) and `show` (through `AdeSessionList.refill`, which re-selects on every record change).
- **Scenario:** the ADE shows chat X, which IDE window W runs; the transcript view, `followBusy` and `ChatPlanHost`
  are on W's `TranscriptModel` (one object across W's chats). In W the user starts New Session (chat Y). In the ADE,
  Open on X: `current()` drops the stale IDE chat (the H1 fix) and `open` builds an ADE chat, but `showChat` returns
  "already shown" (`shownId == X`). Everything stays on W's model; X's resumed agent is shown nowhere. Allow/Reject
  chords settle Y's requests in the IDE; Implement / Approve only / Reject go to `ide.session()`, now Y; X's own
  permission requests are invisible and its turn waits forever. The same happens when a catalog change re-selects X
  and another window W2 now runs it.
- **Fix:** keep the shown `Chat` object and return early only when `shownChat == chat`.
- **Test:** extend `AdeSessionsFxTest.anIdeChatTheWindowNoLongerRunsGetsNoPromptFromTheAde`: after the IDE's New
  Session, `open(record)`; assert the IDE transcript's view count is back to before and the ADE chat's is above 0.

### A2 (High). The ADE resumes a chat an IDE window already runs live: two agents on one ACP session — split view session

- **Where:** `AdeSessions.current` (`:475-485`), `needsResume` (`:495-501`); `WindowManager.showLive` (`:1453`);
  `AgentCoordinator.resumeSession` (`:1036-1040`).
- **Scenario:** the ADE holds its own chat X with a dead agent (a failed or declined resume, Open with the agent off,
  an agent that exited). The IDE resumes X from its Chats list (`showLive` sees `own.isLive() == false`). In the ADE,
  `current(X)` returns its own dead chat and never asks `windows.liveIdeChat` (tried only when `chats` has no entry);
  Open or Send → `needsResume` → a second process on the same session: two writers on one session log. Both sides
  also decide with `isLive()`, false through spawn/initialize/load, so Open in both within one start does the same.
- **Fix:** in `current()`, when the own chat is neither live nor busy, check `windows.liveIdeChat(acp)` and, when a
  window runs it, dispose the own session and return the IDE chat; count "starting" (busy or a pending session id) as
  live in `showLive` and `liveIdeChat`.
- **Test:** `AdeSessionsFxTest` from `aFailedResumeIsTriedAgainAndNeverReplacedByANewSession`'s setup: make an IDE
  coordinator live on the same ACP id, `open(record)`, assert no second resume reaches the fake agent and
  `chat(id).ide != null`.

### W1 (High, rare trigger). Commits made on a detached HEAD in a worktree are lost on removal — #2199

- **Where:** `ui/AdeWorktrees.java:166-190` (`state`), `200-231` (`remove`).
- **Scenario:** `state()` counts `rev-list <record.branch> --not --remotes <base>` and `status`, never what the
  worktree's HEAD is. The agent runs `git checkout <sha>` (or `--detach`) and commits there: `state` says clean, the
  plain "Remove Worktree" question shows, and `git worktree remove` deletes the HEAD and its per-worktree reflog. The
  commits are unreachable, then gc'd.
- **Fix:** in `state()`, also run `rev-list --count HEAD --not --branches --remotes` in the folder and add it; and
  when `symbolic-ref HEAD` is not `refs/heads/<branch>`, report the state as not clean (or unknown).
- **Test:** `AdeWorktreesTest` on a real repo: detach in the worktree, commit, assert `!state(...).clean()`.

### A3 (Medium). A failed or crashed turn in plan mode shows "Plan ready", and Implement can silently do nothing — #2205

- **Where:** `AdeSessions.java:946` vs `:961`; `AdeTurnBox.setBusy` (`:350`), `implement` (`:442-460`);
  `AgentSession.onExit` (`:915`), `setMode` (`:448`).
- **Scenario:** the turn's completion calls `session.busy(false)` before it adds `Failure`, so the box's
  `setBusy(false)` runs with `failed == false` and, in plan mode, starts the `InPlanMode` wait; the later failure
  cannot change the state (`state()` returns PLAN while `waiting != null`). The user gets Implement on a failed turn.
  After a crash, `onExit` clears `client` but not `modes`/`currentModeId`: Implement → `setMode` returns at
  `c == null` without running `then` or saying anything, and the approval is gone. On replay (switch away and back)
  `Failure` comes before `Busy(false)` and the same turn shows "Failed".
- **Fix:** add `Failure` before `busy(false)` (or drop an `InPlanMode` wait in `failed()`); have `setMode` say "no
  session" with no client; clear `modes` and `currentModeId` in `onExit`.
- **Test:** `AdeTurnBoxFxTest` beside `aTurnEndedInPlanModeWaitsAndItsActionsSwitchModeAndPrompt`: plan mode,
  `Busy(false)` then `Failure` → state DONE, failed.

### W2 (Medium). The worktree removal question ignores that the chat came back — #2199

- **Where:** `AdeSessions.java:1170-1180`, `AdeWorktreeFlow.java:114-130`.
- **Scenario:** archive shows the echo's Undo first, then `state` runs off the FX thread (`git status`, up to 10 s in
  a big repo), then the modal asks with no re-check. Archive, Undo, open the chat (its agent resumes in the worktree),
  then the question pops: Yes removes the worktree under a live agent, with `--force` when dirty.
- **Fix:** before asking and again before `remove`, check the record is still archived or deleted and that no chat in
  `chats` or `liveFolders()` uses the folder; drop the archive's Undo once removal starts.

### W3 (Medium). A chat unarchived after its worktree was removed silently runs in the project folder — #2199 / #2204

- **Where:** `AdeWorktreeFlow.java:148-149`; `AdeSessions.folderOf` (`:750-761`), `open` (`:688`).
- **Scenario:** after removal the record has `worktreeFolder = null` but keeps `branch`. Unarchive and open:
  `folderOf` is `projectFolder`, the ACP session resumes there, and the agent, whose history is about the worktree,
  now edits the user's main checkout, among their uncommitted work.
- **Fix:** a record with a branch and no folder is "worktree removed": on open, refuse to resume and offer
  "recreate the worktree from <branch>" or "continue in the project", by explicit choice only.

### W4 (Medium). Unsaved IDE edits in a worktree are not counted before removal — #2199

- **Where:** `AdeWorktrees.state` (`:166-190`), used by `AdeWorktreeFlow.offerRemoval`.
- **Scenario:** the Diff pane's Open in IDE opens worktree files in an IDE window; `state` only asks git, so the
  "Clean: nothing is lost" question shows and the worktree is deleted under a window with unsaved edits there.
- **Fix:** on the FX thread before asking, count dirty buffers under the worktree in every window and name them in
  the question (or refuse); also check `ideWindowOn(folder)`.

### P7 (Medium). "Always" answers given in the ADE are never saved — whichever PR next touches `AdeSessions` (#2206 suggested)

- **Where:** `ui/AdeChatPlace.java:300` (`Host.save()` is empty); `AgentPermissionGrants.answered` adds the rule to
  the shared `Settings` and calls `host::save`.
- **Scenario:** in a session where only the ADE runs, nothing else saves settings and `SharedConfig.shutdown()` only
  flushes queued writes: the rule is gone after a restart, or survives only if an unrelated IDE save runs first.
- **Fix:** an `Owner.saveSettings()` that `AdeSessions` implements with `shared.saveSettings()`, called from
  `AdeChatPlace.Host.save()` (not done here: it needs a method on `AdeSessions`).
- **Test:** `AgentApprovalScopesFxTest` with an ADE place: answer "Always", assert a settings write is queued.

### K1 (Medium). Busy pane terminals are ended without asking at quit and on archive or delete — split view session / #2206

- **Where:** `AdeSessions.java:323-333` (`mayClose` counts working chats only); `WindowManager.java:2337-2343`
  (`busyTerminals` iterates IDE windows only), `2279-2287`, `2351-2358` (ADE-only quit: `saveAdeForQuit();
  Platform.exit()`); `AdeTerminalPane.retain` → `shutdown`.
- **Scenario:** `vim`, a migration or `npm run dev` runs in a chat's Terminal pane. Archive or delete that chat (the
  only one in its folder), or Quit (from the ADE with no IDE window, or from an IDE window whose question lists only IDE
  terminals): the program is killed with no question, even with `terminal.confirmClose` on. The IDE asks in all these
  cases. `docs/ade-side-panes.md` lists only the ADE window close as not done.
- **Fix:** `AdePanes.busyTerminals()` (each kept panel's `busyTabs`), counted in `mayClose` and in
  `WindowManager.busyTerminals()`; the ADE-only quit asks `mayClose`; archive/delete ask
  `TerminalCoordinator.endTerminalsQuestion` before `chatsChanged` when the folder's panel is busy.

### D3 (Medium/Low). A Branch-scope hunk at a file end with no final newline is invisible — #2199

- **Where:** `AdeHunks.java:109-111` (`continue`), `AdeDiffPane.java:446-455`.
- **Scenario:** the file row shows +N −M but no hunk row and no note; the comment says such a hunk is "shown only",
  but it is not shown. The agent appends to a file with no final newline, and the Branch review hides it.
- **Fix:** emit a read-only hunk, or a `NoteRow` ("change at the end of the file with no line end: open in the IDE").
  `AdeHunksTest.aHunkWithNoLineEndNoteIsLeftOut` asserts today's drop and changes with it.

## Low (not fixed)

| Id | Where | What | Fix |
| --- | --- | --- | --- |
| L2 | `LanguageServerSession.java:405-409`, `LspManager.evictIdleHeavy` `:3611` | A slot is freed at dispose, not at process exit: an evicted jdtls (about 1.3 GB) is still exiting while the waiter forks; on an 8 GB machine (cap 1) two overlap for seconds. | Release a DISPOSED session's slot on `exited()`, bounded by `PRIOR_EXIT_WAIT_MILLIS`; DEAD stays immediate. |
| L3 | `LspManager.coldStart` `:3597` | Warm/cold is guessed from the unsuffixed workspace; a start that later claims a suffixed workspace (after `awaitPriorExit` timed out) counts warm and skips the index cap. Rare. | Decide after `claimUsableJdtlsWorkspaceName`, or treat a suffixed claim as cold. |
| L4 | `ProjectDiagnostics.java:84-103`, `ProjectServices.close` `:258-283` | `key()` calls `toRealPath` on every `accept` (FX) and `of()`; `AdeProblemsPane.refresh` calls `of()` per touched file on FX. `close` clears diagnostics before the posted `manager.close()` runs, so queued publishes refill it (nothing shows: the set is unregistered). | Cache resolved roots; clear inside the posted close. |
| L5 | `AdeSessions.adopt` `:232` | `opened.list()` on FX can wait on a catalog index fsync held under the same lock. | Read a snapshot without the write lock. Owner: `AdeSessions`. |
| A4 | `AdeSessions.sendAfterTurn` `:1046-1070` → `sendTo` `:910-915` | A plan comment queued for after the turn is lost when the turn dies (chat not shown), or lands in the composer after an unasked resume (shown). | Put it back in that chat's draft or say so; never resume from a deferred send. Owner: `AdeSessions`. |
| S2 | `session/SessionCatalog.java:353` | Loading resets WORKING to IDLE but not NEEDS_YOU: after a crash or kill a chat keeps "!" for a request that died. | Reset NEEDS_YOU too; the round-trip fixtures of `SessionCatalogTest` use NEEDS_YOU and change with it. |
| P8 | `AdeChatPlace.Ops.projectRoot()` | A worktree chat's "Always" is filed under the worktree path: not shared with the main checkout or sibling worktrees, left behind after removal, inherited by a new worktree at the same path. | Key by the main checkout; prune on removal. |
| P9 | `AgentPermissionGrants.ask` `:64-68` | A relative edit path is checked against `folder` in `ruleFor` and against `projectRoot` in `ask`. ACP sends absolute paths. | Resolve against `folder` first, then test containment in the project. |
| W5 | `AdeWorktrees.java:123-128,162`, `AdeWorktreeChoice.java:121-122` | A blank base resolves to the current branch (or a SHA on a detached HEAD), which the record keeps and the next dialog pre-fills: the next session is cut from the old branch. | Remember only a typed base. Owner: #2199. |
| W6 | `AdeWorktrees.java:146-158` | `git worktree add -b` creates the branch before the checkout; a failed checkout (disk full, long path) leaves `agent/<name>`: a retry with the same name fails, an auto-named one leaks `name-2`. | On GIT_ERROR, delete the branch when it points at `from` with no worktree. Owner: #2199. |
| D4 | `AdeTurnActions.revert`, `status.agent.reverted` | In the ADE the Undo writes closed files to disk, but the status says "nothing is saved". | An ADE wording (needs catalog keys in every locale). |
| K2 | `AdeFolderPane.java:255-265,290-301` | `refreshQueued` spans generations: an event for the new folder coalesces into a refresh queued for the old one, which then draws nothing; Run/Test can stay on "running" until the next run. | Drop the `at == generation` check (`refresh` reads current state), or reset `refreshQueued` in `follow`. |
| K3 | `AdePlanPane.java:145-171` | The unsent plan comment carries over to the next chat; Ctrl+Enter sends it to that chat's agent. The text is visible. | Keep a draft per transcript, or clear on a model change. |
| K4 | `AdePanes.dispose` `:286-292`, `AdeSessions.dispose`, `WindowManager.java:2441` | Close paths have no try/finally: one pane's `dispose` throwing leaves the other terminals alive, the agents undisposed, and at quit skips `projectServices.closeAll()`. No concrete throw found. | Guard each step and log. |
| K5 | `WindowManager.inIdeOn` `:2108-2133` | Open in IDE from a pane adds the worktree to the Projects list for good; nothing removes it after the worktree is removed. | Don't persist agent worktrees as projects, or drop them in `beforeRemoval`. |
| K6 | `AdeSessions.ideWindowClosed` `:1230-1250`, `current()` `:478` | Chats dropped there don't call `panes.chatsChanged()`: a hidden chat's shell lives until the next switch. | Call `chatsChanged()` after the removals. Owner: `AdeSessions`. |

## Checked and sound

- **Worktree names and paths:** `AgentWorktrees.name` keeps only `[a-z0-9-]` (no `../`); git arguments are guarded
  with `--end-of-options` and `GitSafety`; git refuses `worktree remove` on a main working tree.
- **Put-back:** `putBack` checks the text is still what was shown, copies to Local History first, keeps the file's
  charset and dominant line end, and refuses symlinks (NOFOLLOW).
- **Approval rules:** rules are whole keys (`git statusx`, `git STATUS` don't match `git status`); chaining, pipes,
  redirection, substitution, newlines and backslashes fall back to exact text; grants are touched on the FX thread
  only; `agentAllowRules` is in `ConfigImport.SECURITY_KEYS` and settings sync does not carry it; project keys go
  through `PathKeys.key` (real path); the 209→210 migration is additive and idempotent, and a downgrade loses the
  rules (the safe direction); there is no deny list (only allows are remembered).
- **Language-server slots:** `released` is idempotent; a slot taken by a session that died while it waited is undone;
  every exit after admission ends the session; no lock is held while calling out; slots are global and one per shared
  session; `ProjectServicesRegistry`'s `closeToken` closes the cancel-too-late race.
- **Catalog chain:** `SharedConfig.sessionCatalog(Consumer)` orders every write; a failed link does not stop the next;
  `SessionCatalog.update` reads, changes and writes under its lock through `AtomicFileWrite`; an unreadable index is
  moved aside before anything writes.
- **Agent crash mid-turn:** pending requests fail ("Agent process exited"), `busy(false)` cancels permission cards, and
  the status ends FAILED; archive/delete/close during a start bumps the generation and releases the process.
- **Panes:** a hidden pane follows nothing; Run/Test and Problems close their watchers and leases; the window close
  disposes every pane, ends every pane terminal and shuts the pane io pool; stale async listings are dropped; the Files
  pane is read-only and does not follow links.
