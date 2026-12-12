# ADE sessions on remote folders: plan

Status: **plan only, nothing built**, written 2026-12-11 for gap G8 of
[ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md). No code before adl takes the decisions in section 6.

## 1. The gap

Claude Code Desktop runs a session on another machine over SSH, in a saved environment, or in the cloud. The ADE runs
every session on this computer: `ui/AdeProjects.java:231` leaves remote projects out of the sidebar, and the guide
says "the ADE runs its chats on this computer". The plan's non-goals list "remote targets in v1".

Editora already does most of the hard part for the IDE. `process/ExecTarget` runs a command on the host that owns a
folder (SSH through MINA, a WSL distribution, a container), with port forwards both ways
(`forwardLocal`, `forwardFromTarget`). Git, language servers, the terminal, run configurations and the Editora Agent's
`run_command` already go through it ([subsystems/remote.md](subsystems/remote.md#execution)). What is missing is
the ADE's own layer: where the agent process runs, where worktrees are made, and how each pane reads a remote folder.

Cloud sessions stay a non-goal. This plan covers folders Editora can already open remotely: SSH, WSL, containers.

## 2. Where the agent runs

| Agent | Today | Remote session |
| --- | --- | --- |
| Editora Agent (in process) | Runs here; its tools go through `ExecTargets.forPath(folder)` | No change to the agent: it stays here, its tools already run on the target. Checks: file tools read and write through the VFS, Local History snapshots a remote file before a write |
| Claude Code CLI (`claudecli/`) | `ProcessBuilder` here, stream-json over stdio | Started on the target with `ExecTarget.start` (`RemoteProcess` has stdin/stdout/exit): the host's own `claude` (tool id `claude` in Settings → Remote, like `git`), its own login and plan. The argv's paths go through `toTargetPath`; `--mcp-config` and `--append-system-prompt-file` are written on the host |
| External ACP agents | `AcpClient` over a local process | Same as the CLI: their command started through the target |

**Why on the target and not here.** An agent's built-in tools (Bash, Read, Edit) act on the machine it runs on. Run
here, Claude Code would edit local paths that do not exist. Run there, it works as it does on the host today, and
Editora watches the folder over SFTP as the IDE already does.

**Editora's MCP tools.** The agent on the host reaches Editora's MCP server through `forwardFromTarget`: a loopback port
on the host forwarded to the server here, written into the `--mcp-config` the host gets. The token stays as today
(per launch, never in argv). A container or WSL target uses its mapped route instead.

**Idle release, resume, quit.** Unchanged in shape: a remote agent is a `RemoteProcess`; stopping it is
`signalTree`. A dropped connection ends the turn as a failure with "connection lost" and Reconnect, never a silent
hang. Resume reruns the CLI on the host with `--resume`; the session's JSONL stays on the host, where the CLI keeps it.

## 3. Worktrees

`AgentWorktrees` makes `<repo>-agent-<name>` beside the repository with `git worktree add`. On a remote folder: the
same command through the target (GitService already runs git there), the folder on the host beside the repository,
trust inherited from the project as today. The cap, the snapshots (refs), removal and the ways back are all git
commands and work unchanged once they run on the target. Hand off between the folder and a worktree needs a check
that it never copies files through this machine.

## 4. The panes

| Pane | Remote work |
| --- | --- |
| Diff | Git on the target (exists); hunk Undo writes through the VFS with Local History first |
| Plan, transcript, cards | None: data from the agent |
| Terminal | Exists (a PTY channel on the host) |
| Files | The VFS tree, as the IDE's Project view; the filter's file walk must run on the host (`rg --files` there), not over SFTP |
| Run | Running apps: `ss -ltnp` / `lsof` on the target instead of `/proc` here; Open goes through `forwardLocal`. Run Tests: through the target, as the IDE's runner does |
| Problems | Language servers already run on the host for remote files |
| PR | `gh` / `glab` on the target with the host's own credentials (GitHubService already does this) |
| Preview | The page's port via `forwardLocal`; the browser stays here |

## 5. Milestones

| Step | Scope | Exit |
| --- | --- | --- |
| R1 | Sidebar lists remote projects (with the host as a badge); New session on one; Editora Agent only | A turn on an SSH folder edits a file, Local History has the copy, Diff shows it |
| R2 | Claude Code CLI and ACP agents started on the target; MCP through a reverse forward | Same turn with Claude Code on the host; MCP tools answer; Stop and idle release end the remote process |
| R3 | Worktrees on the host; ways back | Worktree session on an SSH project merges back |
| R4 | Files, Run, Preview on the host | Running app on the host opens in Preview |
| R5 | Connection loss, reconnect, quit, smoke on WSL and a container | Pulled cable mid-turn: failure card with Reconnect; nothing hangs |

## 6. Decisions for adl

1. **Reopen the non-goal** for SSH, WSL and containers (not cloud)? Recommended: yes, after feat/ade reaches master.
2. **Agent placement:** external agents on the target (recommended), never here with remote paths.
3. **Host's `claude` login:** the host's own (recommended); Editora never copies credentials to a host.
4. **MCP over a reverse forward** (recommended), or no Editora tools for remote sessions in R2.
5. **Where the session log lives:** Editora's `sessions/<id>.jsonl` here (recommended, as for local sessions), the
   agent's own on the host.
