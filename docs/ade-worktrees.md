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
| `AdePlaceChip`, `AdePlaceChoices` | The composer's chip: project folder or new worktree and its base, before the first prompt (G18) |
| `AdeNewSessionDialog.Form` | The New session fields, holding an `AdeWorktreeChoice` |
| `AdeTurnActions` | A turn summary's Keep All, Undo and Save All for an ADE chat, through the chat's own change sets |
| `AgentSession` | Now owns its change sets, begins and ends its turns, and puts a file's text back (`putBack`) |
| `AdeCommit` | Commit…: what is uncommitted, the drafted message, the question with the files ticked, the git it runs |

All are in `com.editora.ui`. The worktree code reuses the IDE's worktree chats
([subsystems/ai.md](subsystems/ai.md#worktree-chats)): `AgentWorktrees.name`, `AgentWorktrees.place` and
`AgentWorktrees.isAgentBranch` pick the name, the branch and the folder. There is no second worktree layer.

## The branch prefix

A new session's branch starts with the ADE's branch prefix (`adeBranchPrefix`, Settings ▸ AI Agent ▸ ADE sessions, and
`ade.changeSetting`; ADE vs Claude Code Desktop, G14): `agent/` by default, any Git ref prefix, or none.
`GitRefNames.prefixProblem` checks it as the start of a branch name (`prefix + "x"` against `git check-ref-format`'s
rules), so `a..`, `-x`, `x/.`, a space or a control character are refused, in the Settings row's red field and the
palette's card alike; a hand-edited `settings.json` with a bad one falls back to `agent/` (`AgentWorktrees.prefixOf`).
The worktree's folder is named for the name alone, whatever the prefix (`<repo>-agent-<name>`).

It applies to new worktrees only (the dialog, the composer's first prompt, Hand Off to Worktree, a side session).
Before it became a setting (decision 5 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md)), everything that
found an agent branch by its `agent/` prefix was moved to the session's record:

| What | Found by the prefix before | Now |
| --- | --- | --- |
| Removing a worktree (archive, delete, the cap): its branch deleted | `isAgentBranch(branch)` | The record's `branch`, the only one ever passed, and only with no commit of its own |
| A snapshot restored, a worktree made again | `isAgentBranch(branch)`; the folder from the branch after `agent/` | `AdeWorktreeSnapshots.sessionBranch`: the record's branch, never its base; the folder after the prefix in force, else after `agent/`, else after the last `/` (`AgentWorktrees.nameOf`) |
| Hand Off to Worktree refused "already in a session's worktree" | `isAgentBranch(current)` | Also when the project has a branch a record names checked out (`AdeChatOwner.sessionBranches`) |
| The IDE's Chats column: a chat that ran in an agent worktree (its merge and remove rows) | `isAgentBranch(tree.branch)` | Also a worktree folder the catalog records (`AgentCoordinator.Ops.sessionWorktrees`) |

The IDE's own worktree chats (Agent: New Chat in Worktree, Move Chat to Worktree) keep `agent/`: they have no record,
so their prefix is how the IDE knows them. Ready to merge, the sidebar's branch, side sessions, the ways back and
Hand Off to Project Folder already read the record's branch.

## Making the worktree

The New session dialog shows a **Worktree** row when the folder is in a Git repository. `AdeWorktrees.inGitRepo`
looks for `.git` up the folder's tree: a few `stat` calls, no process, re-checked as the folder field changes. A folder
with no Git gets no row, and its request never asks for a worktree, whatever the switch says.

The row (`AdeWorktreeChoice`) has a switch, then the branch prefix (`agent/`; none shown for an empty one) and a
branch-name field, then **from** and a base box.
The name is empty by default (named from the first prompt). The base is an editable list of the project's local
branches (`AdeWorktreeChoice.readBranches`, off the FX thread when the folder changes; a late answer for another folder
is dropped): its first row is empty and reads "main (checked out)", the branch the project has checked out when the
session starts; the others are the rest, sorted; a tag or a commit can be typed (UI/UX review 2026-12-11, W18). Both are
disabled while the switch is off. Under the row, while the switch is on, a line says the name the branch will get: the
one typed (cleaned as the start will clean it), or the one made from First prompt as it is typed, with `-2`, `-3`, …
when a local branch has it (W11). The empty name field shows the same name as its placeholder. The dialog's window is made as tall as its content again each time the row, the hint or the
"not a folder" line comes or goes (`AdeNewSessionDialog.Form.refit`, at the width it has, so the wrapped hint gets
all its lines): it kept its first size, which cut the hint or left an empty band (Linux re-check 2026-12-10, N2).

**Remembered per project.** When the folder changes, the row is set as the project's newest session left it: the
switch on if that session had a worktree (or its branch was kept after one), and its base when the user typed it. A
base left blank is not offered again: it was the branch checked out then, and the next session should come from the
one checked out next time (`baseTyped` false). A project with no session yet gets the switch on and no base
(decision 3). This needs no store of its own: the catalog already records each session's `worktreeFolder`, `branch`,
`baseBranch` and `baseTyped` (`AdeWorktreeChoice.remembered`, pure). A session that never had a first prompt
(`neverPrompted`: no title, no agent session, no worktree or branch) does not count: where it runs is still open in
its composer.

## Worktree setup

H11 of [ade-harness-wants.md](ade-harness-wants.md) (rank 1 of
[round 2](ade-ux-comparison-round2-2026-12-12.md#adopt)): a fresh worktree has no `.env`, no `node_modules` and no
port of its own. A project can commit `.editora/worktree.json` (in the project folder, which may be a subfolder of its
repository):

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- `setup`, `teardown`: a command or a list. They run through the system's shell (`/bin/bash -c`, else `/bin/sh -c`,
  as one script after `set -e`; `cmd.exe /d /s /c` joined with `&&` on Windows), so the first that fails ends it.
  `windows.setup` / `windows.teardown` replace them on Windows when present.
- `copy`: globs, relative to the project, matched against paths with `/` on every system (`*` and `?` stay in a
  folder, `**` crosses folders, `{a,b}`, `[…]`). A matching file of the main checkout is copied into the worktree when
  the worktree lacks it; a matching folder is copied whole. Never a file the worktree has (tracked files are there
  already: what comes over is what git ignores), never a link, never `.git`, at most 10,000 files. A glob that is
  absolute or has a `..` segment makes the file unreadable.
- `ports`: `"3000-3099"`, or one port. Each session gets a port of its own from it, as `EDITORA_PORT`.
- Another key is ignored and named in the session's transcript.

`AdeWorktreeSetup` is the pure part (parse, fingerprint, gate, question, copy, the leases, the shell argv, teardown);
`AdeWorktreeSetupFlow` runs it for the window.

### When it runs

`AdeWorktreeFlow.create` calls `AdeWorktreeSetupFlow.prepare` after `git worktree add`, before the session starts:

1. The file is read off the FX thread (at most 64 KB). No file: the session starts as before.
2. The gate (below). Not allowed: the transcript says why, and the session starts.
3. Off the FX thread: the copy, and the port leased.
4. The session starts. Its transcript follows the setup as a step (`follow`): what was copied, the port, "Setting up
   the worktree: …", then done (with the time) or the failure (exit code and the log's path). A failure also goes to
   the echo area in red. The session starts either way.
5. The setup runs as a run of the Run pane (`AdeConfigRuns.startCommand`): Running lists it under the session's folder
   with its Log and Stop, it is tracked as a Run process (Activity, ended at quit), and the agent's first prompt carries
   its run note (`AdeRunNotes`), so the agent hears it ended and where its output is. It is stopped after 30 minutes.

While it runs, `AdeChatLifecycle.sendTo` holds prompts (`heldForSetup`): the first one (the session's first prompt,
or the composer's) waits and goes when setup ends, failed or not; a second goes back to the composer with a line; a
side session's note or Auto-fix waits for the next prompt. Every path that makes a worktree for a session goes through
`create`: the New session dialog and the start screen, a first prompt that chose a new worktree in the composer (G18),
and a side session an agent started.

### Trust and asking once

The file holds commands someone committed, so nothing in it is used — no command, no copy, no port — until both hold
(`AdeWorktreeSetup.gate`):

- **The project is trusted** (`TrustStore`). An untrusted project's worktree asks the question the session's agent
  would ask a moment later ("Trust “calc” and its agent worktrees?", `AdeWorktreeFlow.trustProject`). No: the step says
  setup did not run.
- **This very file is approved.** `TrustStore.worktreeSetups` keeps, per project folder, the SHA-256 of the file's text
  (line ends made `\n`) the user approved. A file never approved, or changed since, is shown before anything runs:
  setup and teardown commands for this system, the copy globs and the port range, and that it asks again when the file
  changes. **Run Setup** approves it (saved at once with trust); Cancel runs nothing and asks again at the next
  worktree.

Revoking a folder's trust (or all) forgets its approval. The file is read from the **project's main checkout**, never
from the worktree, which the agent may have changed; the Claude Code CLI and the Editora Agent are refused writes to a
project's `.editora` folder already, and an edit made another way only makes the next worktree ask again.

### Teardown and the port

Teardown runs from `AdeWorktreeFlow.beforeRemoval`, after the snapshot and before `git worktree remove`, on every
removal path (archive, delete, the cap, Clean Up Worktrees…). It reads the project's file again and runs only when the
folder is trusted and the file is the approved one; a file changed since says so in the echo area and runs nothing. It
runs in the worktree with the session's `EDITORA_PORT`, stopped after two minutes; a failure is said in red and never
stops the removal.

`AdeWorktreeSetup.PORTS` hands out the ports, process-wide (two ADE windows never give one port twice): a port no live
session holds and nothing on the loopback listens on, starting at a place picked from the folder's path, so a session
usually gets the same port back. A session keeps it until its worktree is removed or Editora quits.
`AgentProcessEnv` (in `com.editora.agent`) gives it to every agent started in the worktree — ACP agents
(`AgentSession.withFolderEnv`), the Claude Code CLI (`ClaudeCodeAgent.startScrubbed`) and the Editora Agent's shell tool
(`RunTools.startHere`) — and the Run pane's own starts there get it too (a configuration's own `EDITORA_PORT` wins). A
session reopened after a restart, or whose worktree was made again from its snapshot, has no lease yet: the first agent
start leases one, finding the project from the worktree's `.git` file (`AdeWorktreeSetup.projectOf`), when its file is
trusted and approved.

## Where a new session runs, in the composer

G18 (decision 3 of [ade-plan.md](ade-plan.md): a visible choice in the composer). A session started with no first
prompt and no branch name typed, in a folder of a Git repository, starts in its project folder with the choice still open
(`AdeChatLifecycle.start`): `AdeChat.runsIn` holds it (`AdePlaceChip.Choice`: worktree or not, the name typed in the
dialog, the base), set as the dialog's row left it. A session left like that and opened again later gets the
project's remembered choice. The composer's row shows it as a chip at its left (`AdePlaceChip`): **Project folder** or
**New worktree from main**. Its menu (it opens upward, as the mode and model chips') offers the two, then "Cut the
worktree from" and the project's local branches, the one checked out first as "main (checked out)"; picking a branch
picks New worktree from it. The branches are read once per project off the FX thread (`AdePlaceChoices`, through
`AdeWorktreeChoice.readBranches`) and kept for the window's life. **Session: Where the Session Runs…**
(`ade.session.choosePlace`, the Session menu's Branch submenu) opens the menu from the keyboard; after the first
prompt it says Hand Off moves a session now. The chip's accessible text says the choice.

The first prompt (`AdeChatLifecycle.firstPromptPlaced`, on the path every prompt takes):

- **Project folder**: the chip goes and the prompt goes as any.
- **New worktree**: the cap's question first when the project is at its cap; then `AdeWorktreeFlow.create` with the
  prompt as the task, so the branch is named from it, from the base chosen. Made, the chat moves there
  (`moveChat`, with no agent session yet, so any agent moves), its transcript says on which branch, the record gets
  `worktreeFolder`, `branch`, `baseBranch` and `baseTyped`, and the prompt goes. While it is made, another prompt
  waits in the composer and the echo area says why.
- **It cannot be made**: the prompt comes back to the composer, the chip shows again, and the red echo offers
  **Start without a worktree**, which sends the prompt in the project folder.
- AI off: nothing is made; the prompt's own path says so and the choice stays.

The choice is remembered per project as the dialog's is: the record the first prompt leaves says what was chosen.
A New session started with a first prompt, or with a branch name typed, makes its worktree at Start, as before:
there is nothing to wait for.

With the switch on, `AdeChatLifecycle.start` hands the request to
`AdeWorktreeFlow.create`. It says "Making the session's worktree…" and runs `AdeWorktrees.create` off the FX
thread:

1. `git rev-parse --show-toplevel` finds the repository. A project in a subfolder of its repository works in the
   same subfolder of the worktree.
2. The base is the one typed, when it names a branch or commit (`rev-parse --verify <base>^{commit}`; a name
   starting with `-` is refused before git sees it). Otherwise it is the branch checked out in the project
   (`symbolic-ref --short -q HEAD`), or its commit when HEAD is detached.
3. The branch name is the one typed (cleaned by `AgentWorktrees.typed`: lowercase ASCII letters and digits joined by
   dashes, at most 40 characters), or else one made from the task (`AgentWorktrees.name`): its words cut at a word's
   end within 32 characters, without the short words it would end on ("the", "in", "de", "la"…) and without the
   prompt's `#word` markers. It was the first five words, which ended mid-phrase (`agent/trim-the-spaces-in-the`)
   and kept the markers (`agent/plan-the-cart-work-planask`; UI/UX review 2026-12-11, V11). A task with no ASCII letter
   or digit (Russian, Chinese, Hindi…) is named by the date and four hex digits of its text's CRC-32
   (`agent/2026-12-11-a3f0`): it was `agent/chat`, `agent/chat-2`, … for every such session (W11). The JDK has no
   transliterator, so there is no Latin spelling of the prompt. The same text gives the same name, so the dialog can
   say it first. A blank task is `chat`. A typed name that a branch or a folder already has is refused. A name from the
   task takes the first free `name`, `name-2`, … An existing agent branch's folder is found again by
   `AgentWorktrees.typed`, which leaves a name it made (or an older one) as it is.
4. `git status --porcelain` counts the project's uncommitted changes.
5. `git worktree add -b agent/<name> <folder> <base>` makes it, through `GitService.guarded` (a `--` before the
   paths, so a name cannot pass as an option). The folder is `<repo>-agent-<name>` beside the repository, as for the
   IDE's worktree chats.

Git runs as a background command (`GitService.runBackground`): no hooks, no prompts, no pager.

When it is made, the window:

- trusts the worktree when the project is trusted, so the agent is not asked about it a second time
  (`TrustStore.trust`, then `broadcastTrustChanged`). When the project is not trusted, the agent's trust question is
  asked once, about the project: "Trust <project> and its agent worktrees?" (`TrustPrompts.agentProject`, from
  `AdeWorktreeFlow.trust`). **Trust Project** trusts the project folder and this worktree, so every later worktree of
  it inherits the trust and asks nothing (full review U6);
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
- **an IDE window** open on the worktree, or on a folder inside it, such as one of its modules (full review W13);
- **ignored**: the ignored files and folders in the worktree (`git ls-files --others --ignored --exclude-standard
  --directory`), such as `.env` or local data. The snapshot does not keep them, so the question names them, in both
  its clean and its red form (W6).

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
and the echo says the worktree is kept for it. The archive's **Undo** marks the session too (`archiveUndone`), so an
Undo pressed before the question shows keeps the worktree even when the chat was not opened again (round-2 W2).

While a session's worktree is being removed or made again, opening the session, restoring it a second time or removing
it again is refused, and the echo says to wait (`AdeWorktreeFlow.working`, full review W7). Once the removal starts,
the echo says so, and the archive's Undo is no longer offered.

On **No**, the worktree stays and the echo says so. On **Yes**:

- The worktree's state is saved first, as a snapshot ref (see [Snapshots](#snapshots)). When the snapshot cannot be
  saved, nothing is removed and the echo says why.
- `git worktree remove` runs in the repository's git folder (`--git-common-dir`), because git will not remove the tree
  it runs in. That works for a bare repository too, which has no main working tree (W8). It runs with
  `--force` only when the worktree had uncommitted files (or an unknown state), and only after the question.
- `git branch -D` runs only when no commit is only on the branch, the worktree's HEAD was on it, and only for the
  session's own branch, as its record names it (any prefix; see [The branch prefix](#the-branch-prefix)). A branch with commits of its own, or one the worktree had moved off, is kept, and the echo says so.
- The record keeps `branch` and `baseBranch`, drops `worktreeFolder`, and records the snapshot ref in
  `worktreeSnapshot`. When the removal fails, the snapshot ref is deleted again and the record is unchanged.
- Deleting a chat says where the snapshot is (`ade.worktree.snapshotKept`), since a deleted session cannot be reopened.
  So does Hand Off to Project Folder when its worktree is removed after it (W5).
- An IDE window the ADE opens on a worktree (the header's **Open in IDE**, a side pane's, **Show IDE window**) is on a
  temporary project: `WindowManager.projectForIde` asks `AdeWindows.inSessionWorktree`, which reads the session
  catalog's `worktreeFolder`s, and makes it with `ProjectManager.createTemporary`. It is never in the Projects list,
  `projects.json`, the active project or the windows a launch restores, and it goes with its window's session file when
  the window closes. A project you had for the folder is used as it is and stays; opening the folder as a project
  yourself (Open Folder) lists the temporary one under its id. It does not map back to the parent project: the window
  has to show the worktree's files, branch and language servers, not the project folder's (round-2 K5).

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
4. `git update-ref refs/editora/snapshots/<session id> <commit> ""` points at it. The empty old value makes it
   create-only: when that ref is there already (the session's worktree removed twice without a restore between), the
   next free `<session id>-2`, `-3`, … up to 50 is taken, so no snapshot overwrites another (W5). Refs under
   `refs/editora/` are not branches or tags: `git log --all` shows them, `git gc` keeps them, and `git push` does not
   send them.

Opening an archived session whose record has a snapshot and no worktree (`AdeChatLifecycle.open`) makes the worktree
again off the FX thread (`AdeWorktreeSnapshots.restore`):

1. The ref is checked: under `refs/editora/snapshots/`, a safe revision, and a commit.
2. The branch, base and folder come from the snapshot's message, else from the record.
3. `git worktree add` checks out the branch again, or makes it at the snapshot's first parent when it was deleted.
   When the branch is there but its tip is not that parent (HEAD had been detached or moved), the worktree is made
   with `--detach` at the parent, so HEAD and its loose commits come back where they were and the branch is left alone
   (W1). The echo then says that HEAD came back detached, since the ways back need the branch, and offers **Check Out
   <branch>** (`git switch <branch>` in the worktree, off the FX thread; full review W10).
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
- Nor is one whose chat this window holds again, whose worktree has unsaved IDE edits, or whose worktree an IDE window
  is open on or in (W2, W4; full review W4).
- The question names, for each worktree, what it holds that only the snapshot keeps: uncommitted files, commits only it
  has, commits off its branch, or that its state could not be read (full review W4). The states are read off the FX
  thread before the question.
- After **Yes**, each one is checked again (the chat came back, an IDE window opened on it, unsaved edits, a removal
  already running) and skipped if it is no longer free.
- On **Yes**, each worktree is removed the way archiving removes it: snapshot first, then `git worktree remove`
  (`--force` only for uncommitted files, which the snapshot holds), and the branch deleted only when no commit is only
  on it. Reopening the session makes its worktree again from the snapshot.
- On **No**, nothing is removed, the session still starts, and the echo says how far over the cap the project is.
- When every other worktree is pinned or running, there is no question; the session starts and the echo says why
  nothing was offered.

The cap counts records of the project with a worktree folder, so a worktree removed outside Editora still counts until
its record is opened or archived.

## Cleaning up

**Clean Up Worktrees…** (G15 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md); `ade.cleanupWorktrees`,
Session menu → Worktrees and the palette) lists every agent worktree Editora made, across projects, and removes the
ones you tick (`AdeWorktreeCleanupDialog`, `AdeWorktreeCleanup`).

- **What is listed** (`AdeWorktreeCleanup.find`): for every repository a catalog record's folder or an IDE local
  project is in, `git worktree list --porcelain` once, keeping the worktrees in a `<repository>-agent-<name>` folder
  (`AgentWorktrees.placeNamed`), on an `agent/…` branch, or named by a record; plus each record's worktree no listing
  named (its folder is gone, or its repository was not reached), so its record can let it go. Paths are compared real
  (macOS's `/var` is `/private/var` to git). A worktree that no record names is *no session*: its session was deleted,
  or it is an IDE worktree chat's.
- **Columns**: the tick, the session (or *no session*), its state (no session, archived, pinned, running, in the
  list), the branch (*detached HEAD* when none), the last change (the newer of the session's `updatedAt` and its HEAD's
  commit time), the size, and what would go (`AdeWorktreeCleanup.wouldGo`: `AdeWorktreeFlow.holds`, and up to three
  ignored files by name).
- **Off the FX thread, as it arrives** (`OffFx`, site `AdeWorktreeCleanup.read`): the listing first (the rows appear),
  then each worktree's state (`AdeWorktrees.state` and one `git log -1`), then each one's size (a `walkFileTree`, links
  not followed). Each answer redraws its row. Closing the dialog sets `cancelled`, which the listing checks per
  repository and the sizes per file. The footer adds up the sizes and the ticked ones', with *measuring…* until all are
  in.
- **Ticked when it opens** (`preselected`): a worktree that can be ticked, whose session is archived or gone, and that
  loses nothing (`State.clean()`, or its folder is gone already). Ignored files alone do not stop it; they are named.
  A worktree that holds work is never ticked for you; tick it and **Remove** asks once more, naming each with what goes
  (a red **Delete Worktrees**, Cancel the default).
- **Never tickable** (`blocked`, the row's and the tick's tooltip says why): a pinned or running session's (running as
  the cap means it: live in a window, working or needing you), one an IDE window is open on or holds unsaved edits in,
  and one being removed or made again now.
- **Removal** (`AdeWorktreeFlow.removeEach`): the ticked ones one at a time, each the way archiving removes one
  (`removeNow`: snapshot ref first, `--force` only for uncommitted files, the branch kept when it has commits of its
  own), after checking `blocked` again. A worktree with no session goes through a record made for it
  (`AdeWorktreeCleanup.recordFor`); nothing can reopen it, so the echo names its snapshot ref. A session's record drops
  its worktree folder and keeps the snapshot, as after an archive. A line under the list says which one is going;
  Cancel during a removal stops after the one under way (the dialog stays open till then); the dialog closes when it
  is done, and the echo area says how many went.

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

A worktree session's header menu (see "The session header" in [ade-sessions.md](ade-sessions.md)) and three commands
take the branch's work back to its base. Each runs only for a session in a worktree, never while its turn runs (Push
included: it commits the worktree's uncommitted files first, full review W1), and one at a time per window. A prompt
sent to a chat while a way back runs for it stays in the composer, and the echo says why. All git runs off the FX thread
(`OffFx` site `AdeWaysBackFlow.git`).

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
uncommitted files are committed first (Push names them, up to 20, since they go to the remote; W11), and asks for their
commit message in a field prefilled with the session's title (`Words.message`; UI/UX review 2026-12-11, W16). A merge
always has the field, since a squash's commit starts with the same message; with nothing uncommitted the field waits
until the squash style is picked (`Words.messageOnSquash`). A message left blank is `ade.back.commitMessage`. A
cherry-pick or push with nothing uncommitted asks for no message. It says where the
base is checked out: nowhere (only the branch moves), clean, or dirty in files this does not touch (they stay as they
are). Merge into Base offers its two styles; the one picked last for the project is picked. It is read back from the
catalog, from the newest record of the project with a merge or squash mark, so it needs no store of its own.

**After the question**, the flow checks again that no turn started while it was up, and refuses if one did (W1).

**Then it lands**, re-planning first. When the branch's head or the worktree's uncommitted state (its tree, from a state
commit) is not what the question showed, it refuses and changes nothing (`AdeWaysBack.changedSince`, W1); Push makes the
same check before it commits, so an edited message never commits files the question did not show. Uncommitted files of
the worktree are committed on the branch (with the message from the question, `--no-verify`; background git runs with hooks off anyway, so naming the files is what guards them). The new commits are
built in memory again (`merge-tree`, `commit-tree`), and only a finished result moves the base:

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
`mergedHead` (the branch's commit that went back) through the catalog's ordered chain. The header shows "Merged into
main", and the echo area offers **Archive and Remove Worktree**, which is Archive with `AdeWorktreeFlow.offerRemoval`:
the same question, and the same `beforeRemoval` hook for the snapshot ref. The header and, when it shows the same chat,
the Diff pane read the branch again at once (`AdePanes.branchChanged`), so a squashed file leaves the Branch scope
without Refresh (Linux re-check 2026-12-10, S12).

**Ready to merge after a way back.** A squash or a cherry-pick leaves the branch's commits outside the base as such,
so `rev-list branch --not base` still counts them. `AdeReadyToMerge` asks `rev-list --count branch --not base
<mergedHead>` for a chat with `merged` set: the commits up to the one that went back are not counted, and only work
after it makes the chat ready to merge again (Linux re-check 2026-12-10, N1; the fix was first written in the merge
rehearsal and lost in the master merge).

## Commit

Gap G3 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md). **Commit…** (`ade.commit`) commits what the shown
session changed on its branch, without taking anything back: in the header's Branch menu (a worktree session and a
project-folder session alike), the Session menu's Branch submenu, the palette, and a recap button. Like the ways
back it runs through `AdeWaysBackFlow` (`commit`): one at a time per window (it shares their busy guard), never while
the session's turn runs (grayed with "The session is still working", `AdeHeaderActions.reason`), a prompt sent while
it runs waits in the composer, and every git reading runs off the FX thread at `AdeWaysBackFlow.git`.

**The plan** (`AdeCommit.plan`, blocking) uses the ways back's readings (`AdeWaysBack.top`, `identity`, `named`):
the branch checked out, and `status --porcelain=v1 -z --untracked-files=all --no-renames`, so a staged rename is its
two paths and both are committed. It refuses outside a repository, on a detached HEAD, with a conflict to resolve,
with nothing to commit, and with no Git identity; the echo area says why and nothing is asked.

**The question** (`AdeCommit.ask`, through `Dialogs.showAndWait`, so tests answer the real dialog) lists the files,
each a ticked check box with what happened to it (new, changed, deleted), and the message in a text area: the
session's title as the first line, cut at 72 characters, then the start of the last turn's reply (its `editora:ask`
comment, code fences, heading marks and emphasis dropped; at most 600 characters, wrapped at 72), else the record's
`lastRecap` (`AdeCommit.draft`). Under the field, "First line: N of 72 characters" turns to the warning colour past 72.
A line names the files an IDE window holds unsaved under the folder (`AdeChatOwner.unsavedUnder`): the commit takes
what is on disk. Another, in the amber ink, says how many lines the session's change left behind (TODO, FIXME, XXX, HACK
and NOTE comments and skipped tests; T8, see [ade-ui-design.md](ade-ui-design.md#left-behind)): read from Git off the FX thread
with the plan (`AdeWaysBackFlow.planned`, `AdeLeftBehind.await`), against the branch's base for a worktree session (the
whole branch's list, as the ship track shows it, not only the files ticked) and against `HEAD` for a project-folder one
(what the commit takes), so it says the same after a restart. It warns only (D6): Commit stays enabled, and a count that fails says
nothing. Commit is grayed while no file is ticked or the message is blank; Cancel holds the focus, as in the
ways back's questions.

**After the question** the flow asks again whether a turn started (W1), then reads the folder again
(`AdeCommit.changedSince`): a ticked file that is no longer uncommitted, or a branch that moved, refuses and nothing is
added or committed. Then two user commands run one after the other through the folder's own `GitService`
(`Host.mutate` → `runWorktreeMutation`, the IDE's Commit's lane, the command log, hooks on): `git --literal-pathspecs
add -A -- <files>`, and only when it went through, `git --literal-pathspecs commit -q -m <message> --only -- <files>`.
`--only` commits exactly the files ticked: a file staged in the project folder and left unticked stays staged.
There is no `--amend`, no `--no-verify` and no push. A failing pre-commit hook fails the commit: the echo area says
it, and a dialog shows what Git and the hooks wrote (`AdeCommit.showFailure`, standard error then standard output).

**Afterwards** the header reads its counts again and the Diff pane, when it shows this session, reads its files
again (`AdePanes.branchChanged`), as after a merge. Local History is not touched: a commit changes no file.

## Hand off

A live session moves between its project folder and a worktree, both ways, and goes on there: the same chat, the same
transcript and the same agent session. `AdeHandOff` holds the git work, `AdeWaysBackFlow` asks and runs it off the
FX thread, and `AdeChatLifecycle.moveChat` moves the chat.

- **Hand Off to Worktree** (`ade.session.handOffToWorktree`), from a project-folder session: makes a worktree on
  `agent/<name>` from the project's current branch (`AdeWorktrees.create`) and moves the uncommitted changes there,
  the way the IDE's Hand Off to Worktree… does (`GitBranchCoordinator.moveChangesToNewWorktree`): a tagged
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

`AdeChatLifecycle.moveChat` then follows M2 decision 2: the record's folder (`worktreeFolder`, `branch`, `baseBranch`)
changes through the catalog's ordered chain, the old `AgentSession` is disposed (its `Place` gives back the old
folder's services), and a new one starts on the new folder, resuming the agent session with the new working folder.
No prompt reaches the agent while it moves: `sendTo`, which every prompt passes (the composer, a recap reply, a plan
card action), puts the text back in the composer and says why. The transcript gets one line saying where the session
went.

## Performance

- The dialog's Git check is a few `stat` calls per edit of the folder field. It starts no process.
- All git runs off the FX thread (`OffFx`, sites `AdeWorktreeFlow.git`, `AdeTurnActions.read` and
  `AdeWaysBackFlow.git`). The snapshot is about eight git runs, once per removal; the restore about six, once per
  reopened archived session.
- The cap check is a pass over the catalog's records when a session starts. It starts no process.
- Clean Up Worktrees… runs only on its command: one `git worktree list` per repository, two or three git runs and a
  folder walk per worktree, all off the FX thread and stopped when the dialog closes.
- Ways back, Commit and Hand off run only on a command. Their merges are in memory (`merge-tree`), so they touch no working
  tree until the last step.
- Worktree setup costs nothing at run time: one small file read when a worktree is made (none without one), and the
  project's own commands. An agent start in a worktree with no port yet reads two small files once.
- The change-set move adds no work to a turn. The same `AgentChangeSets` calls run, on a different instance. The IDE
  panel's write path is unchanged.

## Tests

| Test | What it covers |
| --- | --- |
| `AdeSetupWorktreesTest` | The branch prefix: a valid, empty or refused Git prefix; a worktree made on a custom or empty prefix; after the prefix changed, a session's own branch still deleted with its worktree, its snapshot restored and its worktree made again (record-based, not by prefix); a snapshot or record naming the base refused; Hand Off refused on a session's recorded branch; the IDE's Chats column finds a session worktree on any prefix |
| `AdePlaceChipFxTest` | The composer's chip: shown before the first prompt of a blank session in a Git project, as the dialog left it; the branches listed, the one checked out first; a pick kept; hidden for a non-Git folder and once the first prompt went; the first prompt makes the worktree named from it and the chat moves there; Project folder sends in place; a failed worktree gives the prompt back with the chip; remembered per project, a never-prompted session not counting; the command opens the menu, and says Hand Off after the first prompt |
| `AdeWorktreesTest` | Against a real repository: made on `agent/<name>` from the current branch, or from a base typed; a remote `agent/<name>` counts as taken (W2); a branch made between the name and `git worktree add` takes the next name once (W14); removal in a bare-repository layout (W8); ignored files named (W6); a base that is no branch, or looks like an option, refused; the next free name; a subfolder project; uncommitted changes counted, not carried; not a repository; no commit; a taken name or folder; a `git worktree` error and the "already exists" race; a failed checkout leaves no branch behind, but a branch made meanwhile elsewhere stays; a clean worktree removed with its branch; uncommitted and unpushed work counted and the branch kept; commits on a detached HEAD counted and a HEAD off the branch not clean, the branch kept; no `--force`, no loss; unknown state |
| `AdeWorktreeSetupTest` | `.editora/worktree.json`: parsed (strings or lists, Windows commands, globs, a range or one port, unknown keys named); wrong files say why (not JSON, a glob that leaves the project, a bad range); the fingerprint the same across line ends; copy globs bring in ignored files and whole folders, never overwrite, never a link, never `.git`, `*` in a folder and `**/` across; ports handed out without overlap, never one in use, kept per session and given back; a changed file asks again, an approval is one project's and goes with its trust; teardown runs only the approved file in a trusted folder, in the worktree with its port, gives the port back, and runs through `cmd` on Windows; the worktree's `.git` file names its project; an agent in a worktree gets its port |
| `AdeWorktreeChoiceTest` | The choice remembered per project: none yet, the newest session decides, a removed worktree still counts, a base left blank is not offered again (W5), folders compared normalized |
| `AdeWorktreeSessionsFxTest` | The dialog's switch for a Git project only, on by default, with name and base; set as the project's last session chose; the removal hook runs first and a throw stops it; a chat in its worktree, recorded and trusted, a blank base not remembered and a typed one remembered (W5); a taken name offers to start without one; archiving with a dirty worktree asks first and keeps it on No; a clean one removed with its branch on Yes; archiving keeps a snapshot and opening the session makes the worktree again; a snapshot that cannot be restored offers the project folder; over the cap it asks to remove the oldest done worktrees, never pinned or running ones; No removes nothing and still starts the session; a chat that came back while the question was up keeps its worktree (W2); a worktree removed with no snapshot is made again from its branch after asking, and the project folder is only an explicit choice (W3); unsaved IDE edits in the worktree are named in the red question (W4); an archive's Undo before the question keeps the worktree (round-2 W2); a session is not opened while its worktree is removed, nor restored twice (W7); an untrusted project's worktree asks once and trusts the project (U6); Open in IDE, a pane's open in the IDE and Show IDE open a worktree as a temporary project, never listed and gone with its window, while a project you had stays (K5); an IDE window on a folder inside it counts (W13); a worktree made again on a detached HEAD says so and its Check Out puts the branch back (W10) |
| `AdeNewSessionBranchFxTest` | First prompt says what Enter does; the branch name is said before Start, with `-2` when taken, by date and short id for a Russian prompt, and as typed; the base lists the local branches with "main (checked out)" first, and a late read for another folder is dropped; the dialog falls back to the IDE's active project, then the one used last (W11, V11, W18, V6) |
| `AdeWorktreeSnapshotsTest` | Against a real repository: a round trip with staged, unstaged and untracked files and a deleted branch; saving leaves the worktree, its index and the stash stack alone; a kept branch is checked out again; a gone or foreign ref and no repository refused; a taken folder or a failed restore keeps the snapshot and leaves no worktree or branch behind; a failed save stops the removal; a failed removal drops the snapshot; commits on a detached HEAD survive the removal and come back as HEAD, the branch untouched (W1), and the restore says it came back detached (W10); a second snapshot of one session does not overwrite the first (W5) |
| `AdeWorktreeCapTest` | Under or at the cap asks nothing; over it, the oldest archived, idle or done sessions, just enough of them; never a pinned or running one; other projects and records without a worktree not counted; the question says which worktrees hold work (full review W4) |
| `AdeWorktreeCleanupTest` | Against real repositories: every agent worktree of every repository the catalog or the IDE knows, once, with its newest record or none; a worktree Editora did not make left out; a record's worktree whose folder is gone listed; nothing once cancelled; the porcelain parsed, a detached HEAD with no branch; what is ticked for you (archived or gone, nothing to lose) and what never is; pinned, running, busy, IDE window and unsaved edits blocking; sizes, and a walk stopped when cancelled; what would go, ignored files named |
| `AdeWorktreeCleanupFxTest` | The dialog over real worktrees: no git on the FX thread; the right rows ticked, a pinned row refusing a tick, work never ticked and saying what goes; the footer's totals; work asks first and No removes nothing; Remove one by one with a progress line, through the snapshot, the branch with its own commits kept, a no-session worktree's snapshot named; Cancel during a removal stops after the one under way |
| `AdeWorktreeFlowFxTest` | The cap against real worktrees: one with an IDE window on it is not offered, the question names what one holds, and one whose chat came back during the question is skipped (full review W4) |
| `AdeWaysBackTest` | Against real repositories: a merge commit into a base not checked out; a squash into a checked-out base, untracked files included; uncommitted files committed first; a cherry-pick keeps authors and skips an empty pick; a conflict refused for both, leaving no `MERGE_HEAD` or `CHERRY_PICK_HEAD` and the base clean; a dirty base checkout refused only on shared files; nothing to bring back, already merged, no base; the base moved between plan and land; push to a temporary bare remote |
| `AdeHandOffTest` | To a worktree: the changes move and no stash entry is left; an `agent/…` branch and a non-repository refused. Back: commits and uncommitted files arrive unstaged; a dirty project folder and a conflict refused, the folder untouched |
| `AdeWaysBackGitFailureTest` | Every git command of a merge, squash, cherry-pick, push plan and both Hand offs fails in turn: nothing throws, a way back that did not land leaves the base, its checkout and the repository as they were, and a Hand off that did not finish loses no change |
| `AdeWaysBackFlowFxTest` | The flow with a recording host: a refusal, Cancel, a land failing after the worktree's files were committed, a git that throws, a failed push or commit before it, a second run while one runs, the Hand off flows' refusals, Cancel and failures; the question's words and the remembered merge style; a turn that starts while the question is up, files written meanwhile, and an uncommitted file edited before Push all refuse, and Push names its files (W1, W11); the commit message edited in the question committed first and starting the squash, a blank one the default, and an edited one still refused when the worktree changed while asked (W16) |
| `AdeSessionHeaderFxTest` | The header for a worktree session and a project-folder session; counts against the base, refreshed once per burst; Review shows the Diff pane; merge (squash) marks the session merged and is remembered; conflicts refused before any question; push to a bare remote; Hand off both ways, a dirty project refused; a hand off that lands while its chat sits on the split view's other side shows the moved chat there; a recap reply pressed during a hand off waits in the composer; an agent that cannot move refused, its Branch menu row grayed with why; the Session menu grays the ways back that cannot act; after a squash the counts leave out what the base has and the note is muted; a narrow header keeps the branch and its menu, Review moving into the menu; every header control and Branch menu row has a name (ACC-01), a worktree with no known branch showing no empty link; no git on the FX thread; the branch link copies its name, the Branch menu offers Open PR… and Fix Checks only while a check fails (W17) |
| `AdeCommitTest` | The draft (title then the last turn, wrapped and cut at 72, the agent's comment and Markdown marks gone; no title takes the first sentence; neither the default); the git it runs (literal paths, `--only`, never amend, no-verify or push); a failure's two streams; the plan against real repositories: new, changed, deleted and renamed files, nothing to commit, a detached HEAD, no repository, a conflict, a file changed since asked |
| `AdeCommitFxTest` | The flow with a host running git as a user does: the draft read, a file unticked and the message edited land on the worktree's branch, the base unmoved; Cancel; nothing to commit asks nothing; a turn started while asked, and a file undone while asked, commit nothing; a failing pre-commit hook stops it and its output is shown; a second commit waits. In the window: Commit from the header's Branch menu in a worktree session reads the header again, from the palette in a project-folder session; grayed with why in the Session and Branch menus while a turn runs. The recap's Commit, Merge, New Side Session, Fix Checks and Archive buttons each go through their own question, or say why they cannot act |
| `AgentChangeSetsPerChatFxTest` | Two chats keep separate change sets; undoing a turn in one leaves the other's file and turns alone; Keep All in one leaves the other's; the IDE panel's chat keeps the window's record |

## Not done here

- Worktree setup runs for a worktree made for a new session only: one made again from its snapshot gets its port but
  no copy and no setup (its ignored files went with the old folder). There is no command to run setup again.
- The composer's chip lists local branches only; a tag or a commit is typed in the New session dialog.
- The cap is a constant, not a setting.
- Old snapshot refs of deleted sessions are not pruned; the echo names each one it leaves. `git update-ref -d
  refs/editora/snapshots/<id>` removes one.
- A merge that needs conflict resolution: the ways back refuse and say to merge the base into the branch first.
- Rebase onto the base, and pulling the base into the branch.
- Hand off of an ACP agent's session that already started: its agent would not find it in the new folder.
