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
switch on if that session had a worktree (or its branch was kept after one), and its base. A project with no session
yet gets the switch on and no base (decision 3). This needs no store of its own: the catalog already records each
session's `worktreeFolder`, `branch` and `baseBranch` (`AdeWorktreeChoice.remembered`, pure). The row is a control of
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
- records `worktreeFolder`, `branch` and `baseBranch` in the session's `SessionRecord`, with `projectFolder` still the
  project, so the sidebar groups the chat under its project;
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
| `git worktree add` fails another way | Red echo with git's own words, with **Start without a worktree** |
| The project has uncommitted changes | Not a failure. The worktree starts from the last commit; the transcript's first line says how many changes it does not have, and on which branch they stay |

The red echo is logged in the Message Log (WIN-16). Nothing is recorded and no chat starts until you choose
**Start without a worktree**, which starts the same chat in the project folder.

## Archive and delete

Archiving or deleting a chat calls `AdeWorktreeFlow.offerRemoval` for its worktree. It works out the worktree's
state off the FX thread (`AdeWorktrees.state`):

- **uncommitted**: changed, staged or new files (`git status --porcelain`);
- **unpushed**: commits of the branch that no remote branch and not the base have (`git rev-list --count <branch>
  --not --remotes <base>`);
- **unknown** when git cannot say. Unknown counts as not clean.

Then it asks (`Confirm.ask`). Cancel is always the default button (CONF-02/03/13/14).

- **Clean**: it asks whether to remove the worktree, says it has no uncommitted or unpushed work, and that its branch
  goes too. The button is **Remove Worktree**.
- **Holds work**: the question names the folder, the branch, and what goes: the uncommitted files, the unpushed
  commits, or both. The red button is **Delete Worktree**.
- **Gone**: the folder was removed outside Editora. No question; the record drops the folder.

On **No**, the worktree stays and the echo says so. On **Yes**:

- `git worktree remove` runs from the main working tree, because git will not remove the tree it runs in. It runs with
  `--force` only when the worktree had uncommitted files (or an unknown state), and only after the question.
- `git branch -D` runs only when no commit is only on the branch, and only for an `agent/…` branch. A branch with
  commits of its own is kept, and the echo says so.
- The record keeps `branch` and `baseBranch` and drops `worktreeFolder`.

Before `git worktree remove`, the flow runs its `beforeRemoval` hook off the FX thread, with the worktree still there.
It does nothing yet. The snapshot ref of M5 item 11 (`worktreeSnapshot`) goes there. A throw stops the removal and the
echo area says why.

Archiving keeps its **Undo** in the echo area: when you keep the worktree, the echo says so with the same Undo link.

Undo of an archive (the echo's link) brings the chat back. A worktree removed by then stays removed; its branch
stays when it had commits.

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

## Ways back

A worktree session's header menu (see "The session header" in [ade-sessions.md](ade-sessions.md)) and three
commands take the branch's work back to its base. Each runs only for a session in a worktree, never while its turn
runs, and one at a time per window. All git runs off the FX thread (`OffFx` site `AdeWaysBackFlow.git`).

| Command | What it does |
| --- | --- |
| `ade.session.merge` | Merge into Base: a merge commit (`--no-ff` shape, never a fast-forward) or one squashed commit |
| `ade.session.cherryPick` | Cherry-pick onto Base: copies the branch's commits one by one, author kept |
| `ade.session.push` | Push the branch: to its upstream, or to the repository's remote with `-u` the first time |

`AdeWaysBack` holds the git work, blocking, so the tests drive it against real repositories. `AdeWaysBackFlow` puts
it on the FX thread: plan, ask, land, say.

**The plan comes first.** `AdeWaysBack.plan` works out, without changing anything:

- the commits `base..branch` and the files that would change, uncommitted files of the worktree included;
- where the base is checked out (`git worktree list --porcelain`), and whether that folder has uncommitted changes;
- the result itself: the merge or every pick is built in memory with `git merge-tree --write-tree` against a state
  commit of the worktree (a temporary index, never the real one). A conflict shows here, before any question.

A plan with a reason refuses: nothing to bring back, the base gone, the worktree not on the branch, a merge commit
for a cherry-pick, no Git identity, a conflict (named files), or the base checked out in a folder whose uncommitted
files this would change. The echo area says why, and nothing was changed.

**Then it asks** (Cancel is the default). The question lists up to eight commits and five files, says whether
uncommitted files are committed first, and says where the base is checked out: nowhere (only the branch moves), clean,
or dirty in files this does not touch (they stay as they are). Merge into Base offers its two styles; the one picked
last for the project is picked. It is read back from the catalog, from the newest record of the project with a merge
or squash mark, so it needs no store of its own.

**Then it lands**, re-planning first. Uncommitted files of the worktree are committed on the branch (`ade.back.
commitMessage`, `--no-verify`). The new commits are built in memory again (`merge-tree`, `commit-tree`), and only a
finished result moves the base:

- not checked out: `git update-ref refs/heads/<base> <new> <old>`, which fails if the base moved meanwhile;
- checked out: `git merge --ff-only <new>` in that folder, which never leaves a half merge: it moves or it refuses.

So a conflict, a moved base or a refusing checkout leaves the base exactly as it was: never `MERGE_HEAD`, never
`CHERRY_PICK_HEAD`, never conflict markers. When the commit of uncommitted files went ahead and the rest refused, the
echo says that they stay committed on the branch.

A cherry-pick picks each commit with `merge-tree --merge-base=<commit>^`, keeps its author, name, email and date, and
skips a commit that would change nothing (as `git cherry-pick --empty=drop`).

Push uses the folder's project services' `GitService.runNetwork` with `GitService.pushArgs`, the IDE's push: the
same credential prompts and the same failure reports.

**After a merge, squash or cherry-pick**, the session's record gets `merged` (`merge`, `squash` or `cherry-pick`) and
`mergedHead` (the base's new commit) through the catalog's ordered chain. The header shows "Merged into main", and the
echo area offers **Archive and Remove Worktree**, which is Archive with `AdeWorktreeFlow.offerRemoval`: the same
question, and the same `beforeRemoval` hook for the snapshot ref. A "Ready to merge" state in the sidebar can read
`merged` to stop showing.

## Hand off

A live session moves between its project folder and a worktree, both ways, and goes on there: the same chat, the same
transcript and the same agent session. `AdeHandOff` holds the git work, `AdeWaysBackFlow` asks and runs it off the
FX thread, and `AdeSessions.moveChat` moves the chat.

- **Hand Off to Worktree** (`ade.session.handOffToWorktree`), from a project-folder session: makes a worktree on
  `agent/<name>` from the project's current branch (`AdeWorktrees.create`) and moves the uncommitted changes there,
  the way the IDE's Move Chat to Worktree does (`GitBranchCoordinator.moveChangesToNewWorktree`): a tagged
  `git stash push --include-untracked`, `git stash apply <sha>` in the worktree, then the entry dropped by its tag.
  If the apply fails, the worktree is removed and the changes are applied back; if even that fails, they stay in the
  stash under the named tag. A project with no commit, or already on an `agent/…` branch, is refused.
- **Hand Off to Project Folder** (`ade.session.handOffToProject`), from a worktree session: brings the worktree's
  work (its commits against the project's current commit and its uncommitted files) back to the project folder as
  uncommitted changes. It refuses unless the project folder is clean (the echo names its changed files), and refuses
  on a conflict, with the project folder untouched. It builds the result with `merge-tree` from a state commit, then
  `git read-tree -m -u HEAD <tree>` and `git reset -q`: the files change, the index and branch do not. The worktree
  stays; the echo offers to remove it through `offerRemoval`.

Both refuse while a turn runs, while an IDE window has unsaved files under the folder being left, and for a chat whose
agent cannot be resumed in another folder: an ACP agent's session belongs to its first folder, so only the Editora
Agent, whose chat store is global, moves once it has a session. A chat with no session yet moves with any agent. The
worktree is trusted if the project is.

`AdeSessions.moveChat` then follows M2 decision 2: the record's folder (`worktreeFolder`, `branch`, `baseBranch`)
changes through the catalog's ordered chain, the old `AgentSession` is disposed (its `Place` gives back the old
folder's services), and a new one starts on the new folder, resuming the agent session with the new working folder.
No prompt reaches the agent while it moves: `sendTo`, which every prompt passes (the composer, a recap reply, a plan
card action), puts the text back in the composer and says why. The transcript gets one line saying where the session
went.

## Performance

- The dialog's Git check is a few `stat` calls per edit of the folder field. It starts no process.
- All git runs off the FX thread (`OffFx`, sites `AdeWorktreeFlow.git`, `AdeTurnActions.read` and
  `AdeWaysBackFlow.git`).
- Ways back and Hand off run only on a command. Their merges are in memory (`merge-tree`), so they touch no working
  tree until the last step.
- The change-set move adds no work to a turn. The same `AgentChangeSets` calls run, on a different instance. The IDE
  panel's write path is unchanged.

## Tests

| Test | What it covers |
| --- | --- |
| `AdeWorktreesTest` | Against a real repository: made on `agent/<name>` from the current branch, or from a base typed; a base that is no branch, or looks like an option, refused; the next free name; a subfolder project; uncommitted changes counted, not carried; not a repository; no commit; a taken name or folder; a `git worktree` error and the "already exists" race; a clean worktree removed with its branch; uncommitted and unpushed work counted and the branch kept; no `--force`, no loss; unknown state |
| `AdeWorktreeChoiceTest` | The choice remembered per project: none yet, the newest session decides, a removed worktree still counts, folders compared normalized |
| `AdeWorktreeSessionsFxTest` | The dialog's switch for a Git project only, on by default, with name and base; set as the project's last session chose; the removal hook runs first and a throw stops it; a chat in its worktree, recorded and trusted; a taken name offers to start without one; archiving with a dirty worktree asks first and keeps it on No; a clean one removed with its branch on Yes |
| `AdeWaysBackTest` | Against real repositories: a merge commit into a base not checked out; a squash into a checked-out base, untracked files included; uncommitted files committed first; a cherry-pick keeps authors and skips an empty pick; a conflict refused for both, leaving no `MERGE_HEAD` or `CHERRY_PICK_HEAD` and the base clean; a dirty base checkout refused only on shared files; nothing to bring back, already merged, no base; the base moved between plan and land; push to a temporary bare remote |
| `AdeHandOffTest` | To a worktree: the changes move and no stash entry is left; an `agent/…` branch and a non-repository refused. Back: commits and uncommitted files arrive unstaged; a dirty project folder and a conflict refused, the folder untouched |
| `AdeWaysBackGitFailureTest` | Every git command of a merge, squash, cherry-pick, push plan and both Hand offs fails in turn: nothing throws, a way back that did not land leaves the base, its checkout and the repository as they were, and a Hand off that did not finish loses no change |
| `AdeWaysBackFlowFxTest` | The flow with a recording host: a refusal, Cancel, a land failing after the worktree's files were committed, a git that throws, a failed push or commit before it, a second run while one runs, the Hand off flows' refusals, Cancel and failures; the question's words and the remembered merge style |
| `AdeSessionHeaderFxTest` | The header for a worktree session and a project-folder session; counts against the base, refreshed once per burst; Review shows the Diff pane; merge (squash) marks the session merged and is remembered; conflicts refused before any question; push to a bare remote; Hand off both ways, a dirty project refused; a recap reply pressed during a hand off waits in the composer; an agent that cannot move refused, its Branch menu row grayed with why; the Session menu grays the ways back that cannot act; after a squash the counts start again from the commit that went back and the note is muted; a narrow header keeps the branch and its menu, Review moving into the menu; no git on the FX thread |
| `AgentChangeSetsPerChatFxTest` | Two chats keep separate change sets; undoing a turn in one leaves the other's file and turns alone; Keep All in one leaves the other's; the IDE panel's chat keeps the window's record |

## Not done here

- The composer's own "Project folder / New worktree" choice (decision 3, as sharpened by the UX comparison). The
  control (`AdeWorktreeChoice`) and the per-project memory are here; the composer does not hold it yet.
- The base is typed, not picked from a list of branches.
- The worktree cap per project, and the snapshot ref itself (M5 item 11). The `beforeRemoval` hook is where it goes.
- A merge that needs conflict resolution: the ways back refuse and say to merge the base into the branch first.
- Rebase onto the base, and pulling the base into the branch.
- Hand off of an ACP agent's session that already started: its agent would not find it in the new folder.
