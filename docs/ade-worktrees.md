# ADE worktrees and per-chat change sets

Part of milestone M5 in [ade-plan.md](ade-plan.md), decision 3: a new session on a Git project gets a worktree of
its own on `agent/<name>` by default. This document also covers the move of each chat's turn change sets onto its
`AgentSession`, which the worktree and the Diff pane both need. The Diff pane itself is in
[ade-side-panes.md](ade-side-panes.md#the-diff-pane).

| Class | What it is |
| --- | --- |
| `AdeWorktrees` | Makes, measures and removes a session's worktree with git. Blocking, off the FX thread; no UI |
| `AdeWorktreeFlow` | The window's side: runs `AdeWorktrees` off the FX thread, says what happened, asks before a removal |
| `AdeWorktreeChoice` | Where a session runs: the worktree switch, the branch name and the base; remembered per project |
| `AdeNewSessionDialog.Form` | The New session fields, holding an `AdeWorktreeChoice` |
| `AdeTurnActions` | A turn summary's Keep All, Undo and Save All for an ADE chat, through the chat's own change sets |
| `AgentSession` | Now owns its change sets, begins and ends its turns, and puts a file's text back (`putBack`) |

All are in `com.editora.ui`. The worktree code reuses the IDE's worktree chats
([subsystems/ai.md](subsystems/ai.md#worktree-chats)): `AgentWorktrees.name`, `AgentWorktrees.place` and
`AgentWorktrees.isAgentBranch` pick the name, the branch and the folder. There is no second worktree layer.

## Making the worktree

The New session dialog shows a **Worktree** row when the folder is in a Git repository. `AdeWorktrees.inGitRepo`
looks for `.git` up the folder's tree: a few `stat` calls, no process, re-checked as the folder field changes. A folder
with no Git gets no row, and its request never asks for a worktree, whatever the switch says.

The row (`AdeWorktreeChoice`) has a switch, then `agent/` and a branch-name field, then **from** and a base field.
The name is empty by default (named from the first prompt); the base is empty by default (the branch the project has
checked out). Both are disabled while the switch is off.

**Remembered per project.** When the folder changes, the row is set as the project's newest session left it: the
switch on if that session had a worktree (or its branch was kept after one), and its base when the user typed it. A
base left blank is not offered again: it was the branch checked out then, and the next session should come from the
one checked out next time (`baseTyped` false). A project with no session yet gets the switch on and no base
(decision 3). This needs no store of its own: the catalog already records each session's `worktreeFolder`, `branch`,
`baseBranch` and `baseTyped` (`AdeWorktreeChoice.remembered`, pure). The row is a control of
its own, so the composer can hold the same one when its "Project folder / New worktree" choice arrives.

With the switch on, `AdeSessions.start` hands the request to
`AdeWorktreeFlow.create`. It says "Making the session's worktree…" and runs `AdeWorktrees.create` off the FX
thread:

1. `git rev-parse --show-toplevel` finds the repository. A project in a subfolder of its repository works in the
   same subfolder of the worktree.
2. The base is the one typed, when it names a branch or commit (`rev-parse --verify <base>^{commit}`; a name
   starting with `-` is refused before git sees it). Otherwise it is the branch checked out in the project
   (`symbolic-ref --short -q HEAD`), or its commit when HEAD is detached.
3. The branch name is the one typed (cleaned by `AgentWorktrees.name`), or else the task's first words. A typed name
   that a branch or a folder already has is refused. A name from the task takes the first free `name`, `name-2`, …
4. `git status --porcelain` counts the project's uncommitted changes.
5. `git worktree add -b agent/<name> <folder> <base>` makes it, through `GitService.guarded` (a `--` before the
   paths, so a name cannot pass as an option). The folder is `<repo>-agent-<name>` beside the repository, as for the
   IDE's worktree chats.

Git runs as a background command (`GitService.runBackground`): no hooks, no prompts, no pager.

When it is made, the window:

- trusts the worktree when the project is trusted, so the agent is not asked about it a second time
  (`TrustStore.trust`, then `broadcastTrustChanged`);
- records `worktreeFolder`, `branch` and `baseBranch` (the base resolved; `baseTyped` says whether it was typed) in
  the session's `SessionRecord`, with `projectFolder` still the project, so the sidebar groups the chat under its
  project;
- starts the chat in the worktree. Its `AdeChatPlace` folder is the worktree, so the chat gets that folder's own
  project services (M2, decision 2).

## Failure paths

| What happens | What the window does |
| --- | --- |
| The folder is not in a repository any more | Red echo: the folder "is not in a Git repository", with **Start without a worktree** |
| The base typed is no branch or commit | Red echo naming it, with **Start without a worktree** |
| The repository has no commit | Red echo: "The repository has no commit yet to cut the session's branch from", with **Start without a worktree** |
| The name typed is taken (a branch, or a folder) | Red echo naming the branch, with **Start without a worktree**. Nothing is made |
| `git worktree add` says the branch exists (a race) | The same as a taken name |
| `git worktree add` fails another way | Red echo with git's own words, with **Start without a worktree**. Git makes the branch before it checks out the files, so a failed checkout (disk full, a path too long) leaves `agent/<name>`: it is deleted when it is still at the base and no worktree has it, so a retry can use the same name. A branch someone made meanwhile at another commit stays |
| The project has uncommitted changes | Not a failure. The worktree starts from the last commit; the transcript's first line says how many changes it does not have, and on which branch they stay |

The red echo is logged in the Message Log (WIN-16). Nothing is recorded and no chat starts until you choose
**Start without a worktree**, which starts the same chat in the project folder.

## Archive and delete

Archiving or deleting a chat calls `AdeWorktreeFlow.offerRemoval` for its worktree. It works out the worktree's
state off the FX thread (`AdeWorktrees.state`):

- **uncommitted**: changed, staged or new files (`git status --porcelain`);
- **unpushed**: commits of the branch that no remote branch and not the base have (`git rev-list --count <branch>
  --not --remotes <base>`);
- **loose** and **off its branch**: commits the worktree's HEAD has that no branch and no remote has (`git rev-list
  --count HEAD --not --branches --remotes`), and whether HEAD is the session's branch at all (`git symbolic-ref
  HEAD`). An agent that ran `git checkout --detach` and committed leaves its work only there (round-2 review W1);
- **unknown** when git cannot say. Unknown counts as not clean.

Back on the FX thread, two things git cannot see are added (`AdeWorktreeFlow.Uses`, from `AdeSessions`):

- **unsaved**: files under the worktree that an IDE window holds with unsaved edits (W4). The question names up to five;
- **an IDE window** open on the worktree.

Then it asks (`Confirm.ask`). Cancel is always the default button (CONF-02/03/13/14).

- **Clean**: it asks whether to remove the worktree, says it has no uncommitted or unpushed work, and that its branch
  goes too. The button is **Remove Worktree**.
- **Holds work**: the question names the folder, the branch, and what goes: the uncommitted files, the unpushed
  commits, a HEAD off the branch with its loose commits, unsaved IDE edits, an IDE window open on it. The red button is
  **Delete Worktree**.
- **Gone**: the folder was removed outside Editora. No question; the record drops the folder.

Before it asks, and again after **Yes**, it checks that the chat has not come back (round-2 review W2): archiving
shows Undo at once, and `git status` can take seconds, so you may have undone the archive and opened the chat before
the question shows. When this window holds the chat again, or another chat works in that folder, nothing is removed
and the echo says the worktree is kept for it. Once the removal starts, the echo says so, and the archive's Undo is no
longer offered.

On **No**, the worktree stays and the echo says so. On **Yes**:

- The worktree's state is saved first, as a snapshot ref (see [Snapshots](#snapshots)). When the snapshot cannot be
  saved, nothing is removed and the echo says why.
- `git worktree remove` runs from the main working tree, because git will not remove the tree it runs in. It runs with
  `--force` only when the worktree had uncommitted files (or an unknown state), and only after the question.
- `git branch -D` runs only when no commit is only on the branch, the worktree's HEAD was on it, and only for an
  `agent/…` branch. A branch with commits of its own, or one the worktree had moved off, is kept, and the echo says so.
- The record keeps `branch` and `baseBranch`, drops `worktreeFolder`, and records the snapshot ref in
  `worktreeSnapshot`. When the removal fails, the snapshot ref is deleted again and the record is unchanged.
- Deleting a chat says where the snapshot is (`ade.worktree.snapshotKept`), since a deleted session cannot be reopened.

All of this runs off the FX thread (`AdeWorktreeFlow.removeNow`). Between the snapshot and the removal the flow runs
its `beforeRemoval` hook, a test seam, with the worktree still there. A throw stops the removal, drops the snapshot,
and the echo area says why.

Archiving keeps its **Undo** in the echo area: when you keep the worktree, the echo says so with the same Undo link.

Undo of an archive (the echo's link) brings the chat back. A worktree removed by then stays removed; its branch
stays when it had commits.

## Snapshots

Before any worktree removal (archive, delete, or the cap), `AdeWorktreeSnapshots.save` keeps the worktree's whole
state in one commit, the way `git stash` does, but never on the shared stash stack:

1. The index commit: `git write-tree` of the worktree's own index, as a commit whose parent is `HEAD`.
2. The tree commit: a temporary index (`GIT_INDEX_FILE` in a temporary folder) is filled with `read-tree HEAD` and
   `add -A -- .`, then written. It holds tracked changes, staged or not, and untracked files. Ignored files are not
   kept. The worktree's own index and files are not touched.
3. `git commit-tree` makes the snapshot commit from that tree, with `HEAD` as first parent and the index commit as
   second, under Editora's own identity, so a repository with no `user.name` still works. Its message names the
   session, branch, base and worktree folder.
4. `git update-ref refs/editora/snapshots/<session id>` points at it. Refs under `refs/editora/` are not branches or
   tags: `git log --all` shows them, `git gc` keeps them, and `git push` does not send them.

Opening an archived session whose record has a snapshot and no worktree (`AdeSessions.open`) makes the worktree again
off the FX thread (`AdeWorktreeSnapshots.restore`):

1. The ref is checked: under `refs/editora/snapshots/`, a safe revision, and a commit.
2. The branch, base and folder come from the snapshot's message, else from the record.
3. `git worktree add` checks out the branch again, or makes it at the snapshot's first parent when it was deleted.
   When the branch is there but its tip is not that parent (HEAD had been detached or moved), the worktree is made
   with `--detach` at the parent, so HEAD and its loose commits come back where they were and the branch is left alone
   (W1).
4. `git restore --source=<snapshot> --worktree -- .` brings back the files, and `git restore --source=<snapshot>^2
   --staged -- .` the staged state.
5. The ref is deleted and the record gets its folder back (`worktreeSnapshot` cleared). The folder is trusted when the
   project is.

| What happens | What the window does |
| --- | --- |
| The snapshot cannot be saved (git error, not a repository) | Nothing is removed. Red echo: "The worktree's snapshot could not be saved, so it was not removed" with git's words |
| The removal fails after the snapshot | The snapshot ref is deleted; red echo with git's words; the record is unchanged |
| The snapshot ref is gone or not Editora's | Red echo, with **Open in the project folder** |
| Something is already in the worktree's folder | Red echo naming it, with **Open in the project folder**. Nothing is made and the snapshot is kept |
| `git worktree add` or `git restore` fails | The half-made worktree is removed, a branch the restore made is deleted, and the snapshot is kept. Red echo with **Open in the project folder** |

**Open in the project folder** opens the chat without its worktree, in the project folder, for the rest of the
window's life. The snapshot stays, so the next window tries again.

### A worktree removed with no snapshot

A record can name a branch (or a base) and no worktree folder with no snapshot: the folder was removed outside
Editora, or before snapshots. Such a chat's history is about the worktree, so opening it never resumes it in the
project folder by itself (round-2 review W3). `AdeWorktreeFlow.remake` asks first:

- **Make Worktree**: `git worktree add` of the branch, in the folder its name gives (`AdeWorktreeSnapshots.remake`);
  the record gets the folder back and the chat opens there.
- **Cancel**: the session is not opened. The echo offers **Open in the project folder**, the explicit choice.
- The branch is gone, the folder is taken, or git fails: a red echo with **Open in the project folder**.

## The cap

A project holds at most `AdeWorktreeCap.CAP` (15) session worktrees. When a new session with a worktree would go over
(`AdeWorktreeCap.over`), the window asks before it starts the session:

- The question lists the sessions whose worktrees it would remove, oldest (`updatedAt`) first, as many as it takes to
  get back to the cap. The button is **Remove Worktrees**; Cancel is the default.
- Only sessions that are archived, idle or done are offered. A pinned session, or one that is running (live in a
  window, working, or needing you), is never offered.
- Nor is one whose chat this window holds again, or whose worktree has unsaved IDE edits (W2, W4).
- On **Yes**, each worktree is removed the way archiving removes it: snapshot first, then `git worktree remove`
  (`--force` only for uncommitted files, which the snapshot holds), and the branch deleted only when no commit is only
  on it. Reopening the session makes its worktree again from the snapshot.
- On **No**, nothing is removed, the session still starts, and the echo says how far over the cap the project is.
- When every other worktree is pinned or running, there is no question; the session starts and the echo says why
  nothing was offered.

The cap counts records of the project with a worktree folder, so a worktree removed outside Editora still counts until
its record is opened or archived.

## Change sets per chat

Before M5, every chat in a window shared the window's turn change sets (`Ops.agentChanges`). Each `AgentSession` now
holds its own `AgentChangeSets`, and with it its own turns, Keep/Undo state and turn summaries:

- `AgentSession(place, files, changes)` takes the change sets to record into. The IDE window's AI Agent panel passes
  the window's own, `ops.agentChanges()`. MCP edits, terminal turns and the gutter review use that same record, so the
  IDE panel behaves exactly as before.
- Every other chat (`AgentCoordinator.startSession`, and so every ADE chat) gets new change sets of its own.
- `beginTurn()` and `endTurn()` move from the coordinator to the session. `endTurn()` adds the turn summary (Keep,
  Review, Undo, Save) to the chat's transcript and returns the turn.
- The write paths record before-texts into `this.changes`, not into the window's.

An ADE chat's turn summary buttons go through `AdeChatPlace`'s `Ops` to `AdeTurnActions`:

- **Keep All** marks every file of the turn as reviewed, as it is now.
- **Review** shows the Diff pane on that turn.
- **Undo** asks the IDE's question (it names later turns that change the same files). Then each file goes back
  through `AgentSession.putBack`. A file the turn created is left, as in the IDE.
- **Save All** saves the files an IDE window has open and unsaved. A closed file is already on disk.

`AgentSession.putBack(file, expected, text)` is the one way the ADE puts text back:

- With an open buffer, it is one undoable edit (`DiffCoordinator.restore`), and only while the buffer still holds
  `expected`.
- With no buffer, it is a conditional write through `ProjectFileWriter`: a Local History copy first, the file's own
  encoding and line ends, and only while the disk still holds `expected`. An IDE window showing the file unmodified
  reloads it.
- It answers null when done, or the reason it did nothing.

## Performance

- The dialog's Git check is a few `stat` calls per edit of the folder field. It starts no process.
- All git runs off the FX thread (`OffFx`, sites `AdeWorktreeFlow.git` and `AdeTurnActions.read`). The snapshot
  is about eight git runs, once per removal; the restore about six, once per reopened archived session.
- The cap check is a pass over the catalog's records when a session starts. It starts no process.
- The change-set move adds no work to a turn. The same `AgentChangeSets` calls run, on a different instance. The IDE
  panel's write path is unchanged.

## Tests

| Test | What it covers |
| --- | --- |
| `AdeWorktreesTest` | Against a real repository: made on `agent/<name>` from the current branch, or from a base typed; a base that is no branch, or looks like an option, refused; the next free name; a subfolder project; uncommitted changes counted, not carried; not a repository; no commit; a taken name or folder; a `git worktree` error and the "already exists" race; a failed checkout leaves no branch behind, but a branch made meanwhile elsewhere stays; a clean worktree removed with its branch; uncommitted and unpushed work counted and the branch kept; commits on a detached HEAD counted and a HEAD off the branch not clean, the branch kept; no `--force`, no loss; unknown state |
| `AdeWorktreeChoiceTest` | The choice remembered per project: none yet, the newest session decides, a removed worktree still counts, a base left blank is not offered again (W5), folders compared normalized |
| `AdeWorktreeSessionsFxTest` | The dialog's switch for a Git project only, on by default, with name and base; set as the project's last session chose; the removal hook runs first and a throw stops it; a chat in its worktree, recorded and trusted, a blank base not remembered and a typed one remembered (W5); a taken name offers to start without one; archiving with a dirty worktree asks first and keeps it on No; a clean one removed with its branch on Yes; archiving keeps a snapshot and opening the session makes the worktree again; a snapshot that cannot be restored offers the project folder; over the cap it asks to remove the oldest done worktrees, never pinned or running ones; No removes nothing and still starts the session; a chat that came back while the question was up keeps its worktree (W2); a worktree removed with no snapshot is made again from its branch after asking, and the project folder is only an explicit choice (W3); unsaved IDE edits in the worktree are named in the red question (W4) |
| `AdeWorktreeSnapshotsTest` | Against a real repository: a round trip with staged, unstaged and untracked files and a deleted branch; saving leaves the worktree, its index and the stash stack alone; a kept branch is checked out again; a gone or foreign ref and no repository refused; a taken folder or a failed restore keeps the snapshot and leaves no worktree or branch behind; a failed save stops the removal; a failed removal drops the snapshot; commits on a detached HEAD survive the removal and come back as HEAD, the branch untouched (W1) |
| `AdeWorktreeCapTest` | Under or at the cap asks nothing; over it, the oldest archived, idle or done sessions, just enough of them; never a pinned or running one; other projects and records without a worktree not counted |
| `AgentChangeSetsPerChatFxTest` | Two chats keep separate change sets; undoing a turn in one leaves the other's file and turns alone; Keep All in one leaves the other's; the IDE panel's chat keeps the window's record |

## Not done here

- The composer's own "Project folder / New worktree" choice (decision 3, as sharpened by the UX comparison). The
  control (`AdeWorktreeChoice`) and the per-project memory are here; the composer does not hold it yet.
- The base is typed, not picked from a list of branches.
- The cap is a constant, not a setting.
- Old snapshot refs of deleted sessions are not pruned. `git update-ref -d refs/editora/snapshots/<id>` removes one.
- Hand off between the project folder and a worktree in the ADE (M5 item 10).
- Merge, Cherry-pick and Push from the session header (M4 item 4).
