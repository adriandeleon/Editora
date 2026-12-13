# ADE: side sessions and subagents (plan, 2026-12-10)

Status: built on 2026-12-11: A1 (see [As built (A1)](#as-built-a1)), A2, the subagent card (see
[As built (A2)](#as-built-a2)), S1, the catalog (see [As built (S1)](#as-built-s1)), S2, side sessions started by the
user (see [As built (S2)](#as-built-s2)), S3, side sessions started by agents (see [As built (S3)](#as-built-s3)), and
S4, the Editora Agent's session tools (see [As built (S4)](#as-built-s4)). Every milestone is built. adl took all eleven recommended decisions on 2026-12-11 (see [Decisions](#decisions)).

This is row 26 of the feature matrix in [ade-full-review-2026-12-10.md](ade-full-review-2026-12-10.md) ("Subagents,
side sessions": ✗ in the ADE, ✅ in Claude Code Desktop, Codex and VS Code), the last large gap that
[ade-plan.md](ade-plan.md) keeps as "later" ("Side sessions reporting back … needs agent-to-agent plumbing").

## Problem

Two different things go by the name, and the ADE lacks both.

**(a) An agent's own subagents, inside one turn.** The Claude Code CLI agent already starts subagents through its
`Agent` tool (formerly `Task`), often several at once. Its stream-json marks every message a subagent sends with
`parent_tool_use_id`. `ClaudeStream` reads that field, and `ClaudeUpdates` then drops every such event ("a subagent's
messages are left out: its tool call shows it"). So the transcript shows one row, "Agent: Explore the catalog code",
spinning for four minutes, then its report. The user cannot see what the subagent read or ran, why it takes long, or
which subagent a permission card comes from.

**(b) Side sessions: chats started from another chat.** Work that splits into independent pieces is split by hand
today. The user opens New session once per piece, pastes in the context, watches each chat, and copies each recap
back into the first chat. The agent cannot start a chat, ask a running one something, or hear that one has finished.
And nothing links the chats: the sidebar shows them as unrelated rows in the project.

This plan was itself written by a side session. A Claude Code Desktop session working on the ADE started it with a
brief, in its own worktree. It shows under its parent in that app's sidebar, and when it ends its turn the parent
gets a note quoting the start of its report. That loop is what the ADE lacks.

## Goal

- **(a) Subagents shown.** A subagent call is a card in the transcript, folded by default, with the subagent's own
  tool rows inside it. While it runs, the folded card shows its latest step. A permission card from a subagent says
  which one asks.
- **(b) Side sessions.** A chat can start real ADE chats, by the user or by its agent through Editora's MCP tools
  (`start_session`, `send_to_session`, `list_sessions`). Each runs in its own worktree by default, is linked to its
  parent in the catalog, nests under the parent in the sidebar, and sends a note back to the parent's transcript
  when it ends a turn.
- The user stays in charge: an agent asks before it starts a session, a child never runs in a more permissive mode
  than its parent, and only the user answers a child's permission requests.
- Nothing is loaded and no cost is paid until a chat has a subagent card or a side session.

Non-goals:

- **Cloud sessions.** They stay a non-goal of the ADE ([ade-plan.md](ade-plan.md)).
- **Agent teams with a shared task board**, where peers claim tasks from one list. The ADE gives each child a brief,
  and the child reports back to its parent.
- **Merging children's branches by themselves.** Each child keeps the ways back that every worktree chat has (Merge
  into base, Cherry-pick, Push, Open PR); the user or the parent's agent uses them.
- **Side sessions in the IDE's AI Agent panel**, at first: see D11.
- **A subagent framework for every agent.** The ADE shows the subagents an agent reports; it does not add any to
  agents that have none, except possibly the Editora Agent (D10).

## What the others do

Checked in the public docs on 2026-12-10; nothing was installed or driven. Claims the docs did not confirm are marked
*(unverified)*.

| Product | Subagents in one turn | Side sessions started from a session |
| --- | --- | --- |
| Claude Code CLI | The `Agent` tool (renamed from `Task`, which still works), up to 20 at once and 3 levels deep by default; custom ones in `.claude/agents/*.md`; may run in the background; `isolation: worktree` gives one a worktree from the default branch | n/a (one session per process) |
| Claude Code Desktop | As the CLI, plus a background tasks pane for the session's subagents, shells and workflows | Suggested tasks offer Start session, Start all or Do it here; a session started that way shows under its parent in the sidebar. Claude can list, read and message other sessions; a message arrives as a card naming its sender |
| Codex (app, CLI, IDE) | Subagents on by default, spawned when asked or when `AGENTS.md` says to; each has its own agent thread, open from the app or `/subagents`; they inherit the parent's sandbox and approvals | Local or worktree per chat, Hand off between them; cloud tasks in their own workspace, ending in a diff or PR |
| Cursor *(its docs now redirect to docs.grok.com as "Grok Build"; the rename is press-reported, unverified)* | Subagents in `.cursor/agents/*.md`, foreground or background, parallel `Task` calls; one level of nesting; on request each in its own worktree or cloud VM, merged by the parent | Agents Window runs a chat on this machine, a new worktree or the cloud; `/best-of-n` runs one task on several models, each in a worktree |
| VS Code + Copilot | A `task` tool (Copilot harness) or `runSubagent`; shown as an indicator with **Open Subagent**; subagent chats are read-only and not in the sessions list; nesting off by default | **Nested sessions**: separate, interactive chats grouped under a parent, started by the user or an agent, blank or forked, optionally in a new worktree (a fork shares the parent's) |
| JetBrains Air / Junie | Junie CLI subagents in `.junie/agents/`, with Claude-like frontmatter, run in parallel; whether they nest is unverified | Air's Sessions tool window has a **Sub-agents** option that nests child sessions under their parent; sessions run locally, in a new worktree or in the cloud |

What the products agree on:

- **Two kinds, kept apart.** VS Code says it most plainly: a subagent is a read-only part of its parent's turn, shown
  from the parent's transcript; a nested session is a chat of its own, listed under its parent. Claude Code Desktop
  draws the same line (subagents in the background tasks pane, side sessions in the sidebar). This plan does too:
  part A and part B below.
- **Children nest under the parent** in the session list: Claude Code Desktop and VS Code; Air nests even its agents'
  subagents there.
- **A worktree for a child** is offered everywhere (Claude Code's `isolation: worktree`, Cursor on request, VS Code's
  New Worktree, Air's New Local Worktree). The ADE makes it the default, as it does for every chat.
- **A child does not get more rights than its parent.** Codex says so outright: subagents inherit the parent's
  sandbox and approvals, and a custom agent cannot override them.

Two behaviours of Claude Code Desktop are not in its public docs. They are known from the session that started this
plan, which the app told how it works: when a child ends a turn its parent gets a note quoting the first 400
characters of the child's report, and a parent that is idle with no child still working is continued with that note.

Sources: Claude Code [subagents](https://code.claude.com/docs/en/sub-agents),
[headless / stream-json](https://code.claude.com/docs/en/headless),
[Agent SDK subagents](https://code.claude.com/docs/en/agent-sdk/subagents),
[desktop](https://code.claude.com/docs/en/desktop); Codex
[subagents](https://learn.chatgpt.com/docs/agent-configuration/subagents),
[worktrees](https://learn.chatgpt.com/docs/environments/git-worktrees), [cloud](https://learn.chatgpt.com/docs/cloud);
Cursor / Grok Build [subagents](https://docs.grok.com/build/agents-window/subagents),
[worktrees](https://docs.grok.com/build/agents-window/configuration/worktrees); VS Code
[subagents](https://code.visualstudio.com/docs/agents/run/subagents),
[manage sessions](https://code.visualstudio.com/docs/agents/run/sessions/manage-sessions),
[agent harnesses](https://code.visualstudio.com/docs/agents/run/agent-harnesses); Air
[start a session](https://www.jetbrains.com/help/air/air-in-ides-start-a-session.html),
[manage sessions](https://www.jetbrains.com/help/air/air-in-ides-manage-sessions.html); Junie
[CLI subagents](https://junie.jetbrains.com/docs/junie-cli-subagents.html); ACP
[subagents](https://agentclientprotocol.com/protocol/v1/subagents),
[tool calls](https://agentclientprotocol.com/protocol/v1/tool-calls),
[RFD updates](https://agentclientprotocol.com/rfds/updates),
[session fork RFD](https://agentclientprotocol.com/rfds/session-fork).

## Design

### Part A: subagents inside one turn

#### ACP already has them

Since 2026-11-20 ACP has subagents as **child sessions** (the Subagent Sessions RFD, completed; v1 needs the client
to opt in with `clientCapabilities.subagents: {}`):

- The agent announces a child on the parent session with `sessionUpdate: "subagent_update"`: the child's `sessionId`,
  `title`, `description`, `state` (`running`, `requires_action`, `idle` with an optional `stopReason`, or `unknown`),
  `cwd`, and `capabilities.cancel` when the client may cancel it. Every field but the id is a patch.
- The child's messages, tool calls and permission requests then arrive as ordinary `session/update`s and
  `session/request_permission`s carrying the child's `sessionId`.
- A parent's tool call can point at the child with a display-only content item `{"type": "session", "sessionId": …}`.
- The client may only cancel a child (`session/cancel`, when it says it can be cancelled). It cannot prompt, load or
  close one, and `session/list` does not return children.

That is part A exactly: a child that belongs to its parent's turn, which the client shows and may stop. So Editora
takes ACP's model as is, rather than marking subagent updates in a `_meta` field of its own:

| Agent | What it sends today | After A1 |
| --- | --- | --- |
| Claude Code CLI (Editora's own wrapper) | Every message from a subagent carries `parent_tool_use_id`, the id of the `Agent` call that started it. Only its `tool_use` and `tool_result` blocks come by default; its text and thinking need `--forward-subagent-text`. `ClaudeUpdates` drops them all | `ClaudeCodeAgent` speaks ACP's subagent sessions (below) |
| External ACP agents | Whatever they send. Whether `claude-agent-acp`, `codex-acp` and the others send `subagent_update` yet was not checked | Shown the same way, as soon as Editora opts in |
| Editora Agent | No subagents (`harness/` has no such tool) | Nothing, until D10 |

**Editora as a client** (`AcpClient`, `AgentSession`):

- `initialize` sends `clientCapabilities.subagents: {}`.
- A `subagent_update` makes or patches a `SubagentRun` under the session. `AgentSession` routes every update and
  permission request whose `sessionId` is a known child to that run, and refuses any other unknown session id, as
  today.
- A `session` content item on a tool call ties the call's row to the run, so the run shows as that row's card. A run
  that no tool call names gets a card of its own where it was announced.
- **Stop** on a running card sends `session/cancel` for the child when its `capabilities.cancel` allows; otherwise
  the card has no Stop.

**The Claude Code CLI wrapper** (`ClaudeCodeAgent`, `ClaudeUpdates`) maps the CLI's stream onto that:

- The CLI is started with `--forward-subagent-text`, so a subagent's words reach the card.
- The first event of a subagent announces a child session. Its id is the parent session's id plus the CLI's
  `agent_id` (the docs say to match on `agent_id`: a resumed subagent's events carry the new call's tool use id). Its
  title is the `Agent` call's description, and its state `running`. The `Agent` call's card gets the `session`
  content item.
- The subagent's `tool_use` blocks become `tool_call`s on the child (with their file, kind and, for an edit, the diff
  from `rememberBefore`), its tool results `tool_call_update`s, its text and thinking chunks on the child.
  `ClaudeUpdates.streamed` is keyed by message id already, so two subagents at once do not mix.
- The `Agent` call's result ends the child (`idle`). A background subagent answers at once with
  `status: "async_launched"` and reports in a later turn; its child stays `running` until the CLI says it ended.
  Which stream event says so is read from a recording in A1.
- **Permissions.** The CLI's `can_use_tool` request names its tool use. That tool use arrived first, in a message
  marked with its parent, so the wrapper sends `session/request_permission` on the child's session id. The card then
  reads "Agent: Explore the catalog code wants to run `mvn -q test`". If a recording shows the CLI asking before the
  tool use reaches the stream, that request goes on the parent session, unnamed, as today.
- **Edits.** A subagent's writes go through the same before-write and after-write hooks as the main agent's, so Local
  History, the chat's change sets and the turn summary include them already.

#### The model

`TranscriptModel` gains `SubagentRun`s and two events: `Subagent` (a run announced or patched) and the existing
events carrying a nullable `runId`. A run keeps:

- its child calls, in order, each merged to one state per call as top-level calls are today;
- its text, joined, kept to `SUBAGENT_TEXT_CHARS` (8,000; the rest is counted, not kept: the parent's call has the
  report as its result);
- its state, the counts (calls, running, failed), the start time, and the latest child's title for the folded line.

Everything counts toward the model's `MAX_ENTRIES` and `MAX_CHARS`, so a run of 500 child calls cannot grow the model
past its bounds.

**A run can outlive its turn.** A background subagent keeps working after the turn that started it ends. Its card
keeps its live line; the turn's own Working row ends as today. While a run is `running` the chat is not releasable
(`AdeIdleAgents`), and the CLI process stays up (the CLI's own limit is ten minutes).

`ClaudeTranscript` keeps the child updates in `claude-cli-chats/<id>.jsonl` like any other update, so a resumed chat
shows its subagent cards folded, with their steps. The 8 MB cap per file applies as before.

#### The card

The row of the tool call that started a run (for the Claude Code CLI, the `Agent` call, which
`ClaudeUpdates.describe` already titles "Agent: …") becomes a subagent card in `AdeTranscript`:

```
▸ ◌ Agent · Explore the catalog code · Explore         12 steps · 1 m 12 s
      Reading SessionCatalogJson.java                     ← folded: the latest step, while it runs
▾ ✓ Agent · Check the migration tests · general         7 steps · 41 s
  │ ⚙ Search "schemaVersion" in src/test                ✓
  │ 📄 Read SessionCatalogMigrationTest.java             ✓
  │ ⚙ Run mvn -q -Dtest=SessionCatalog* test            ✓
  │ … Messages (3)                                       ← the subagent's own text, folded
  │ Report: "Both migrations are covered; …"             ← the call's result, as today
```

- **Folded by default**, running or done. While it runs, one line under the head shows the latest step,
  changed at most once a frame (the session's `PacedDrain` paces it already).
- **Open** shows the child rows, drawn by `AgentToolCard` as top-level calls are, indented, with a rule on the left.
  The subagent's text is one folded **Messages (n)** row; the report is the call's result.
- **Parallel subagents** are one card each, in the order they started. Two running at once both show their latest
  step.
- **In the flow.** An open card adds its child rows to the transcript's `VirtualFlow` as entries of their own, so a
  long run is virtualised like the rest; folding takes them out. A folded card is one entry and one node however many
  steps it has.
- **Keys and access.** Enter or Space folds and opens; Right opens and Left folds, as on a sidebar heading. The
  card's accessible text says the agent's description, its state, the step count and whether it is open.
- **Show Every Step** (the verbosity toggle) opens every subagent card while it is on.

**The IDE panel** shows the same model. It gets the folded card only (head and latest step), with **Show steps in
the ADE**: the panel's list is not virtualised the way the ADE's is, and the steps are what the ADE is for (D1).

### Part B: side sessions

#### The record

`SessionRecord` gains three fields:

| Field | Type | Meaning |
| --- | --- | --- |
| `parentId` | nullable `String` | The catalog id of the chat that started this one; null for a top-level chat |
| `startedBy` | `USER` or `AGENT` | Who started it: the user from a chat, or the parent's agent through `start_session` |
| `notesSeenAt` | `long` (epoch ms, 0 when none) | On a parent: the newest child turn end its agent has been told about (see [Notes](#the-note-back-to-the-parent)) |

**Schema 1 → 2.** Earlier fields (`baseTyped`, `merged`, `mergedHead`) were added without a bump, because losing them
on a downgrade cost little. These change the catalog's structure. The bump makes a build that only knows schema 1
copy the index to `index.json.v2.bak` before it writes, as `SessionCatalog.keepNewer` already does, so a downgrade
keeps the links on disk. The migration itself adds nothing: every existing chat is top-level. `SessionCatalogJson`
writes the fields only when set, so a catalog with no side sessions changes only its schema number. S1 also pins the
catalog's shape in `StoreShapeGuardTest`, which today pins only `agent-sessions.json`.

**Invariants**, kept by `SessionCatalog` on `add` and `update`, refused with a reason otherwise:

- the parent exists and is not archived;
- no cycle: a chat is never its own ancestor;
- depth at most 2: a side session may start its own, which may not (D6).

The ADE also keeps a child in its parent's project (`AdeProjects.projectOf` of both agree); the catalog is pure and
knows no projects.

`SessionCatalog` gains `children(id)` and `family(id)` (the top chat and everyone under it), answered from an index
rebuilt with the snapshot, never by scanning per row.

#### Starting a side session

**By the user.** **Session: New Side Session…** (`ade.newSideSession`) on the shown chat, in the Session menu, the
row's context menu and the palette. It opens New session filled from the parent:

- the parent's project, agent and model; its mode, or the nearest the clamp allows (see
  [Permissions](#permissions));
- **New worktree** on, its base the parent's branch at its last commit when the parent has a worktree, else the
  parent's base. Uncommitted work in the parent stays there; the dialog says so when the parent has any;
- **Context:** **Fresh** (the first prompt only) or **Fork** (the parent's chat so far, D3). Fresh by default;
- the first prompt empty, with the focus in it.

**By the agent**, through `start_session` (below). The parent's transcript shows a permission card first (D2):

```
The agent wants to start a side session
  "Port the catalog migration test to schema 2"
  in a new worktree from agent/side-sessions-plan · Claude Code CLI · Ask
  [Start]  [Start, and allow for this chat]  [Not now]
```

The brief is shown folded under the title. **Start, and allow for this chat** is the card's usual session scope: it
is the rule key `ask:start_session` in `AgentPermissionGrants`, never offered as Always.

Either way the child is an ordinary chat: an `AgentSession` on an `AdeChatPlace`, a record in the catalog, a worktree
made by `AdeWorktrees.create` on `agent/<name>`. The worktree is trusted when the project is, as Hand off already
does. The cap of 15 worktrees per project counts children; when a child would pass it, a user-started child gets the
usual question, and an agent-started one is refused with a reason the agent reads, and the user sees why on the
card.

#### Editora's MCP tools

Three tools are added to `McpToolCatalog`. They are offered only to a chat the ADE runs, and act only within the
caller's family:

| Tool | Arguments | What it does |
| --- | --- | --- |
| `start_session` | `title`, `prompt` (the brief), `context` (`fresh` or `fork`, default `fresh`), `worktree` (default true), `base` (optional), `mode` (optional) | Asks the user (the card above), then starts a child of the caller and sends it the brief. Returns its id, title, branch and folder; or why it was refused (declined, a cap, the depth, the worktree cap, a mode above the caller's) |
| `send_to_session` | `session`, `message` | Sends a message to the caller's child, or to its parent. To a child: an idle child gets it as a prompt at once (a released one is resumed first), a working child gets it in its prompt queue, marked as from the parent. To the parent: it arrives as a note (below), never as a prompt |
| `list_sessions` | none | The caller's family: id, title, status, branch, +N −M, PR, and the start of its last message (as the note quotes it) |

Stopping, archiving, deleting and merging a child stay with the user. A tool call from outside the family is refused
the same way as one naming an unknown id, so an agent learns nothing about other chats.

**Knowing the caller.** The MCP relay that serves a chat its tools (`McpConnectCommand.relayCommand`, passed in
`session/new` by `editoraTools()`) does not say which chat it serves today. [ade-browser.md](ade-browser.md) needs
the same thing for its one tab per chat (milestone B1). Whichever lands first builds it:

- each chat gets a random token, given to the relay through its environment, not its command line, where any local
  user could read it. ACP's stdio MCP server entry has an `env` list (`AcpJson.McpServer` gains it), and the Claude
  Code CLI's `--mcp-config` file is already owner-only;
- the relay sends it with each call, and `McpWindowRouter` maps it to the chat;
- a call with no token, or an unknown one, gets no session or browser tools. The user's own MCP clients, connected to
  Editora's server from outside, never see them.

**The Editora Agent** takes no MCP: its tools are `ToolRegistry` entries. S4 gives it the same three, as a
`SessionTools` group calling the same service, so the rules are the same code.

**External ACP agents** get the tools with Editora's other tools, through the `editora` MCP server in `session/new`,
with no change to ACP.

#### The note back to the parent

When a child's turn ends, done, failed or stopped, its parent hears it in two ways.

**In the parent's transcript**, a note card (`TranscriptEvent.SideNote`, drawn by `AdeTurnCards`):

```
⑂ Side session · Port the catalog migration test to schema 2      ✓ done · 3 m
  "Added SessionCatalogMigrationTest.twoToOne and …"                  ← start of its last message, 400 chars
  agent/port-migration-test · +84 −3 · PR #2281
  [Open]  [Open beside]  [Review changes]
```

- **Open** shows the child; **Open beside** shows it in the split's other side; **Review changes** opens the Diff
  pane on the child's worktree.
- A child waiting on you gets a note too ("Side session X needs you"), with **Open**. Only the user answers it (D8).
- A note is one entry, made once per child turn, never per update.

**To the parent's agent.** Notes are not prompts. When the parent's next turn starts, the notes of child turns that
ended after its `notesSeenAt` go in front of the prompt, as one block marked as reports from side sessions (data, not
the user's words), then `notesSeenAt` moves on. A note quotes the child's last message up to 2,000 characters, plus
its status, branch and diff size; the agent can read more with `list_sessions` or the child's files.

**Waking the parent (D7).** When a child's turn ends, the parent is idle, and no other child in the family is working,
the ADE starts a turn on the parent with the notes alone, like Claude Code Desktop's side-sessions event. At most
`AUTO_TURNS` (5) such turns in a row with no prompt from the user; after that the notes wait for the user's next
prompt, and the parent's row shows them as unread. A parent released while idle is resumed for it, the same way a
prompt to a released chat is.

**When the parent is not live** (the window let go of it, or no ADE window is open), the note card is written to the
parent's transcript log (`sessions/<id>.jsonl`) and the record is marked unread; `notesSeenAt` holds what the agent
still needs to hear. Nothing is lost when the app quits.

#### The sidebar

Children nest under their parent's row, inside the project tree from [ade-projects.md](ade-projects.md):

```
▾ Editora                              3     +
  ▾ ◌ Side sessions plan            ⑂ 2
  │   Pinned · agent/side-sessions · 2 m · Claude Code CLI
  │ ├ ◌ Port the migration test
  │ └ ✓ Check ACP for subagents
    ✓ Catalog wording
```

- **The parent row** gets a fold chevron and a family badge, ⑂ and the number of children. Folded, the parent's glyph
  shows the family's most urgent state: ! when a child needs you, else ◌ when any works. The row indicators being
  added to every row (the PR icon and count, the unread and working dots) stay the row's own; the badge sits after
  them, and its accessible text says "2 side sessions, 1 working".
- **Children** are indented one step, a grandchild (D6) at the same step as its parent child, so the tree never gets
  deeper than one indent. They keep their own glyph, second line and indicators.
- **Needs you** lifts a waiting child as it lifts any chat, naming it "Side sessions plan › Port the migration test".
  A folded parent never hides a waiting child.
- **Order.** A family sorts by its newest member's activity, so a working child lifts its parent. Children sort
  newest first under the parent. Pinning the parent pins the family.
- **Keys.** Right opens a family and Left on a child goes to its parent, as on a project heading. Up and Down stop at
  children of an open family. Ctrl+1…9 count children that show.
- **Filter.** A child that matches shows under its parent, the parent muted when it does not match.
- **Archived view.** A family archived together shows nested there too.
- **Cost.** The nesting comes from `family` in `AdeSessionList.placings`, once per catalog change, never per row. The
  guard of 50 projects and 500 chats rebuilding within 4 ms gets 100 families in its fixture.

The session header of a parent gets **Side sessions: 2 working, 1 done**, a menu of its children. A child's header
names its parent with a link back.

The IDE's Chats column stays flat. A child's second line there says "Side session of <parent>".

#### Permissions

- **The mode clamp.** A child never starts in a more permissive mode than its parent's at that moment. For the agents
  whose modes Editora knows the order of (`AgentModes.rank`): the Claude Code CLI's Plan < Ask < Edit < Auto
  (`ClaudeCli.Mode`: `plan`, `default`, `acceptEdits`, `auto`), and the Editora Agent's Plan < Ask < Edit. For an
  agent whose modes have no known order, the child starts in the parent's mode exactly, and `start_session` refuses
  any other. The user may change a child's mode by hand afterwards: the clamp limits what an agent asks for, not the
  user (D5).
- **Rules.** "Allow for this session" answers stay each session's own, as today. A child does not inherit its parent's.
  "Always allow in this project" rules are the project's, so they apply to the child as to any chat there.
- **Who answers a child's permission card.** The user, in the child's transcript: from Needs you, the note's **Open**,
  or Next waiting. The parent's agent cannot answer one, and `send_to_session` cannot carry an answer (D8). One card,
  as today: the first answer from any view wins.
- **Agents.** An agent-started child runs the parent's agent. The user may pick any agent in New Side Session.

#### Limits

- **Live children per family:** at most `LIVE_CHILDREN` (4) children working or waiting on you at once (D4). Past it,
  `start_session` is refused with the reason, and New Side Session says how many are running.
- **Live agents per window:** children count against `AdeIdleAgents.LIVE_EXTERNAL_CAP` (6), as any chat does. A child
  that ended its turn is released after the idle delay like any chat; its note is already out.
- **Language servers.** Each child worktree is a new folder, so on a Java project it wants its own jdtls, and a new
  worktree's jdtls is a cold index ([ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md): 1.9 GB peak, about 67 s
  alone, 25–44 s to first diagnostics with five cold at once). `LspSlots` already caps them (1 / 2 / 5 / 6 live heavy
  servers at 8 / 16 / 32 / 64 GB, one or two cold indexes at a time). The family limit keeps a parent from queueing
  more children than the slots serve. A child whose server waits for a slot says so in its status, as today.
- **Depth:** 2 (D6).

#### Archive and delete

- **Archive a parent** asks: "Archive Side sessions plan and its 2 side sessions?" with **Archive All** and **Archive
  Only This Chat**. Children still working are named and stopped (**Archive and stop**, as today). Each worktree goes
  through `AdeWorktreeFlow.offerRemoval`, gathered into one question that lists every worktree and what it holds.
- **Archive a child** takes it out of the family's live view. Its parent gets no note.
- **Children of an archived parent** that were kept list as top-level chats, with "from <parent>" on their second
  line.
- **Unarchive a parent** offers its children archived with it.
- **Delete a parent** deletes only the parent unless **Also delete its 2 side sessions** is ticked. That option is
  off by default, since delete cannot be undone (D9). Children kept become top-level chats (`parentId` cleared).
- **A parent deleted elsewhere** (another process, `letGoVanished`) leaves its children top-level the same way.

### Why side sessions are not ACP child sessions

ACP's child sessions (part A) are the agent's: the client may watch and cancel one, never prompt, resume or close it,
and `session/list` leaves them out. A side session is the opposite: a chat the user can open, talk to, review, merge
and archive, which outlives its parent's turn. So side sessions are Editora's, started through MCP tools that every
ACP agent already gets with Editora's other tools, and nothing in ACP needs to change.

ACP has two more pieces nearby, neither needed here:

- `session_message` (with `senderSessionId` and `recipientSessionId`) carries messages between a parent and its
  children inside one agent. Side sessions' notes go through Editora instead, because the two chats may run different
  agent processes.
- `session/fork` is a draft RFD (`unstable_session_fork`), shipped by some adapters. D3's Fork uses it where an agent
  advertises it.

## Performance and memory

- **Nothing until used.** No class of side sessions or subagent cards loads on an IDE-only start
  (`AdeClassesNotLoadedTest`), and a chat with no family pays only the null `parentId` check per row.
- **Subagent events** go through the session's `PacedDrain` (at most one apply per frame), as every update does. A
  folded card changes one line per frame at most and builds no child rows. `AdeTranscriptCostFxTest` gets a run of
  500 child calls: folded it is one node; open, the flow builds only the rows on screen.
- **The model's bounds hold:** child calls count toward `MAX_ENTRIES` and `MAX_CHARS`.
- **The catalog:** the family index is rebuilt with the snapshot, once per change.
- **Each child is a chat:** one agent process (a `claude -p` process for the Claude Code CLI agent), its worktree,
  and maybe a language server. S2 measures a parent with four Claude Code CLI children on the Editora repository
  (memory of each process, time to the first note) and adds it to
  [ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)'s budget.
- **A/B:** ADE startup and transcript streaming with a running subagent card on screen; more than 10 % worse = fix or
  justify.

## Milestones

Each is one PR against `feat/ade`, with its user guide page (`user-docs/guide/ade.md`), CHANGELOG line and strings in
every catalog.

| | What | Done when |
| --- | --- | --- |
| A1 | ACP subagent sessions: Editora opts in, `AgentSession` routes a child's updates and permission requests to its `SubagentRun`, `TranscriptModel` keeps runs within its bounds; `ClaudeCodeAgent` announces the CLI's subagents as child sessions (with `--forward-subagent-text`), background ones included; `ClaudeTranscript` keeps them | A fixture recorded from the real CLI (`scripts/claude-cli-fixtures/record.py`) with two parallel `Agent` calls and one background one replays into a model with three runs, each with its own child calls and text, the background one ending after its turn; a permission from a subagent names it; a `FakeAcpAgent` scenario sending `subagent_update` shows the same; a resumed chat has the runs |
| A2 | The subagent card in `AdeTranscript` (folded, latest step, open, keys, access, Show Every Step) and the folded card in the IDE panel | `AdeSubagentCardFxTest`: open and fold by mouse and keys, the latest step updates while folded; the cost test's 500-step run is one node folded; accessible names in the Pauta sweep |
| S1 | Catalog: `parentId`, `startedBy`, `notesSeenAt`; schema 2 and its migration; `children`, `family`; the invariants; the shape pinned in `StoreShapeGuardTest` | `SessionCatalogMigrationTest` 1 → 2 keeps every record, all top-level; a cycle, a third level and an archived parent are refused; `StoreShapeGuardTest` pins the shape |
| S2 | Side sessions started by the user: New Side Session, the sidebar's families, the note card, the notes in the next prompt, the parent's header menu, archive and delete; memory measured | `AdeSideSessionsFxTest`: start a child from a parent, the child's turn ends, the parent shows the note and its next prompt carries it; a folded parent with a waiting child shows ! and the child is in Needs you; the 500-chat sidebar guard with 100 families; memory of a parent and four children recorded |
| S3 | Agents start them: `start_session`, `send_to_session`, `list_sessions`; the per-chat relay token (or B1's, if it landed); the start card; the mode clamp; the limits; waking the parent and its cap | A `FakeAcpAgent` turn calls `start_session`, the card is answered Start, the child runs, and the parent is woken once with its note; a call with no token sees no session tools; a child asked above its parent's mode is refused; the fifth live child is refused with its reason |
| S4 | The Editora Agent: the three tools in its `ToolRegistry`; its own subagent tool if D10 says so | A harness test starts a child through `SessionTools` and hears its note |

A1 and A2 do not depend on S1–S4, and can come first: they make what the Claude Code CLI agent already does visible.

### As built (A1)

A1 (2026-12-11) gives the model and the plumbing; nothing new is drawn yet. Where it differs from the design above,
this section is what the code does.

**The protocol.** `AcpJson.initializeParams(mapper, true)` sends `clientCapabilities.subagents: {}`; `AgentSession`
asks for it, for the ADE's chats and the IDE panel's alike; other callers (`AcpClient.initialize()`, such as the AI
actions' agent client) keep the old handshake. In A1 the IDE panel ignored runs, as the ADE did. `AcpJson` parses `subagent_update` into `UpdateKind.SUBAGENT` with a `SubagentPatch` (only the fields
the agent sent; a state given as a bare string is read too; `capabilities.cancel` as an object means cancellable,
`capabilities: null` or `{}` means not). A tool call's `session` content item becomes `Update.childSession`, and a
permission request keeps its `sessionId` (`PermissionRequest.sessionId`).

**The model.** Not the nullable `runId` on existing events the design had: two new events, so a view that does not
know subagents ignores them and never draws a child's step as the chat's own.

- `TranscriptEvent.Subagent(SubagentRun)`: a run announced or patched. `SubagentRun` (in `com.editora.session`) is
  the run's state: id, linked tool call, title, description, state, stop reason, error, cancellable, start and end
  time, counts (calls, running, failed), latest step, messages and kept text.
- `TranscriptEvent.SubagentStep(run, step)`: one child step (`ToolCall`, `AgentText`, `Thought`) of that run.
- `TranscriptModel.subagent(patch)` makes or patches a run; `linkSubagent(child, toolCallId)` ties it to the parent's
  call, whichever of the two comes first; `subagentStep(run, step)` merges a child call to one state per call and
  joins a child's text by kind, keeping `SUBAGENT_TEXT_CHARS` (8,000) of it. `runs()`, `run(id)`, `runCalls(id)`,
  `runTexts(id)` and `activeRuns()` read them back, and `attach` replays them to a new view.
- A run's steps count toward `MAX_ENTRIES` and `MAX_CHARS`. Over the bounds the oldest entry goes first, a run with
  all its steps; a lone run left over the bounds loses its oldest steps.
- A run that ends (`idle`) ends its unfinished child calls `failed` and settles its own pending permission requests
  unanswered, which `AgentSession` sends to the agent as `cancelled`, as ACP asks of a client.
- In A1, `AdeTranscript` and `AgentPanelView` ignored both events (A2 draws them); the `Agent` call's row was
  unchanged. `TranscriptLog` (the ADE's transcript log) does not log runs yet.

**Routing** (`AgentSession`): an update or permission request whose `sessionId` is an announced run goes to that run
(text chunks joined per run); a permission card from a run is titled `agent.subagent.permission` (*Subagent “Check
the tests”: Run mvn test*). An unknown session id that no run claims is applied to the chat, as before A1: refusing
it, as the design says, would change what today's agents show. `cancelSubagent(runId)` sends `session/cancel` for a
running, cancellable run (A2's Stop calls it). `AdeIdleRelease` keeps the agent of a chat with an active run.

**The Claude Code CLI wrapper.** Checked against CLI 2.1.332:

- The subagents' text is asked for with `forwardSubagentText: true` in the stream-json `initialize` control request,
  which has the same effect as `--forward-subagent-text`. The field rides on the handshake Editora sends anyway;
  a flag an older CLI does not know could stop it from starting. Only a client that opted in gets it.
- A subagent is announced at `system/task_started` (`task_id` is the `agent_id`; `tool_use_id`, `description`,
  `subagent_type`, `is_backgrounded`; tasks whose `task_type` is not `local_agent`, such as background shells, are
  not subagents). Its child id is `<chat id>/<agent_id>`. The announcement is a `subagent_update` with
  `capabilities.cancel` and `_meta.editora.background`, then a `tool_call_update` with the `session` item on the
  `Agent` call.
- Its `assistant` and `user` lines (`parent_tool_use_id`, `agent_id`) become the child's text, tool calls and tool
  results. Subagents stream no deltas, so each message arrives whole.
- It ends at `system/task_notification` (`completed` → `idle`/`end_turn`; `failed` → `idle`/`error` with the
  summary as the error; `stopped`/`killed` → `idle`/`cancelled`), or at the `Agent` call's result for a foreground
  one. A background one answers the call at once (`tool_use_result.status: "async_launched"`) and ends later; the
  CLI then starts a turn of its own (an `init`, then a `result` with `origin.kind: "task-notification"`), which the
  wrapper shows as the chat's. When the process ends, every running child ends `cancelled`.
- Permissions: `can_use_tool` carries the asking subagent's `agent_id`, so the request goes on the child's session;
  the child is `requires_action` while it waits and `running` after.
- Stop: `session/cancel` on a child sends the CLI's `stop_task` control request with its `task_id`.
- `ClaudeTranscript` keeps `subagent_update`s and marks a child's lines with `_editoraSession`, so a resumed chat
  replays its runs with their steps; a run still running when the chat was kept is shown `idle`/`cancelled`, its open
  calls `failed`. A client that did not opt in is replayed none of it.
- Without the opt-in, the wrapper leaves subagents out as before.

**The fixture.** `subagents.jsonl` was recorded from the real CLI with no account: `record.py` runs it in a scratch
`HOME` against `scripts/claude-cli-fixtures/fakeapi.py`, a local scripted Messages API (a fake key,
`ANTHROPIC_BASE_URL` on 127.0.0.1, telemetry off). The stream is the CLI's own; only the model's replies are
scripted: two foreground `Agent` calls (Alpha runs `touch`, which asks permission; Beta reads a file) and a
background one (Gamma globs, ending after the turn).

**Tests.** `TranscriptModelSubagentTest` (runs, links either way, merging, text cap, bounds, end, permissions,
attach), `AcpJsonSubagentTest`, `AcpClientSubagentsTest` and `AdeSubagentRunsFxTest` (`FakeAcpAgent`'s
`#subagents`: two runs, a permission from one, Stop), `AdeIdleReleaseFxTest` (`#bgsubagent`), `ClaudeSubagentsTest`
(the fixture through `ClaudeUpdates`) and `ClaudeCodeAgentSubagentsTest` (through `AcpClient`: three runs, the
background one ending after its turn, the permission's child id and states, `stop_task`, no opt-in, resume).

### As built (A2)

A2 (2026-12-11) draws the runs. Where it differs from the design above, this section is what the code does.

**The card** is `AgentSubagentCard`, shared by both views. Its head is a `PressableBox` (a button to the keyboard and
a screen reader) holding the chevron, the state glyph, *Agent · title · role* (*Agent · title* when the title begins
with the role, `AgentSubagentCard.showsRole`), *n steps · duration*, and Stop while the run is active and cancellable.
The duration is the time the run worked (`SubagentRun.worked`): the model counts the time it waits on the user (a
permission of its own, or `requires_action`) in `waited`/`waitingSince` and leaves it out (ADE UI/UX review
2026-12-11, V8). Stop's accessible text names the run: *Stop subagent Explore the code* (C13). The line under the head shows the latest step while the run is active, its error
if it failed, or else *Report:* and the first line of the call's result. Its accessible text is
`agent.subagent.accessibleOpen` or `accessibleFolded` (*Subagent Explore the code, running, 3 steps, folded*).
Stop calls `AgentSession.cancelSubagent` and is disabled until the run's next state. A past chat's cards (`AdePastChat`)
have no Stop.

**In the ADE** (`AdeTranscript`):

- A run is the entry `AdeTranscriptEntry.Run`. Once it is linked, it takes the place of its call's `Tool` entry,
  whichever of the two came first. The call's later updates go to the run (merged), and its result is the report.
  A run that no call names gets a card of its own where it was announced.
- Folded is the default: one entry and one node. Opening it inserts one `RunCall` per child call (an `AgentToolCard`,
  indented, with a rule on its left) and one `RunMessages` row (*Messages (n)*, folded, holding the subagent's words
  rendered as Markdown, at most once a pulse while they stream, and folded past 20 lines, C13) right after it. A run
  that ended with a report ends the open card with a `RunReport` row (*Report*, Markdown, folded past 20 lines), kept
  up to date as the call's result grows; the card's Copy copies the report once the run ended (C3). Those rows come from `TranscriptModel.runCalls`/`runTexts`, so a late view or a resumed chat opens
  with the same steps. While the card is open, a new step adds or updates its row; folding takes the rows out of the
  flow and drops their nodes.
- Keys: Enter and Space (the head's own), Right to open, Left to fold. With the keyboard's place on the card
  (`Alt+↑`/`Alt+↓`), the same keys work from the transcript.
- Trimming over the bounds never leaves a step row without its card. `clear` and `forget` drop the run's maps.
- Runs are not abandoned at the turn's end: a background run goes on after it, and the run's own state says when it
  ends.
- The ADE has no Show Every Step toggle, so nothing opens all cards at once. The IDE panel's `stepDetail` does not
  open its cards either, because they never open (below).

**In the IDE panel** (`AgentPanel.subagent`, through `AgentPanelView`): the same card, folded only. It takes the place
of its call's card (a call in a quiet line leaves it, and the card follows the line), and the call's later
updates become its report. *Show steps in the ADE* runs `ops.openAde()`, as **Window ▸ Open ADE** does. It opens the
ADE but not this chat's steps, since an IDE window's chat is not one of the ADE's (D1).

**Performance.** `AdeTranscriptCostFxTest.aFiveHundredStepSubagentFoldedIsOneNode` streams a 500-step run live with
its card on screen. Folded, it is 1 entry and 12 nodes. Opened, its 500 rows are virtualised (39 nodes held, within
`NODE_CACHE`). Folded again, they are gone. A step redraws a folded card on the next pulse
(`AgentSubagentCard.showSoon`), once however many steps come before it, and the card's style class changes only with
the run's state. A/B against feat/ade before A2 (which draws no card): a scratch bench (40 measured runs after 20
warm-ups, seven paired rounds, Linux, headless, on a loaded machine) attaches a 50-turn chat holding a 500-step run
to a shown `AdeTranscript`, then streams 1,000 more step events with the run on screen. Attach medians: 13.5 ms on A2
against 16.2 ms (median ratio of paired rounds 0.86). Streaming medians: 1.1 ms against 1.7 ms (ratio 0.71). A2 is
not really faster: that is the machine's noise, but neither is worse. Before the per-pulse redraw, streaming took 13
to 20 ms against 1.1 ms. ADE startup loads none of this: `AgentSubagentCard` is first loaded when a run is shown, and
`AdeClassesNotLoadedTest` still passes.

**Tests.** `AdeSubagentCardFxTest`: the run takes its call's place, folded with its latest step; it opens and folds by
mouse, by keys on the head and by keys on the transcript; new steps while open; the messages row; the report; Stop
once, and no Stop in a past chat; linked first or never; a late view; every control named (ACC-01); the IDE panel's
card. `AdeTranscriptCostFxTest` covers the 500-step run.

## As built (S1)

The catalog half of part B, with no UI (2026-12-11). Where it differs from the plan above, this section is right.

- **`SessionRecord`** gains `parentId` (nullable; a blank or invalid id reads as null), `startedBy` (`StartedBy.USER`
  or `AGENT`, `USER` when absent or unknown) and `notesSeenAt` (epoch ms, never negative), with `withParent(parent,
  by)`, `withNotesSeenAt` and `hasParent()`. Every other `with…` keeps them.
- **`SessionCatalogJson`** writes `parentId` when set, `startedBy` only for `AGENT` and `notesSeenAt` only when above
  0, so a catalog with no side sessions differs from schema 1 only in its `schemaVersion`.
- **`SessionCatalog.SCHEMA_VERSION` is 2.** A schema-1 index is read as it is, every chat top-level, and written as
  schema 2 at the next change; reading it writes nothing.
- **The invariants** live in `SessionCatalog.add` and `update`, under the catalog's lock, so they hold however many
  windows write. A link that breaks one throws `SessionCatalog.FamilyRefused` (an `IllegalArgumentException`, as a
  duplicate id already was) carrying a `Refusal`: `PARENT_MISSING`, `PARENT_ARCHIVED`, `CYCLE` or `TOO_DEEP`, each with
  a sentence for an agent or a log. Nothing is written or announced. `update` checks only a change of parent: a rename,
  an archive or a status change of a child whose parent was archived later is not refused, and making a chat
  top-level never is. Moving a chat counts the levels of children it takes along. `MAX_DEPTH` is 2: top, child,
  grandchild (D6).
- **`refusalForChildOf(parentId)`** answers "may this chat start a side session now?" without a record, for S2's
  New Side Session and S3's `start_session`; `add` checks again under the lock.
- **`children(id)`** (newest first, archived included) and **`family(id)`** (the top chat, then each child followed
  by its own, siblings newest first) read a `View` (the sorted list, each chat by id, each parent's children) that is
  rebuilt under the lock with each change and read without it, like `list`. `find` now reads it too, so it no longer
  waits for a write's fsync. With no side sessions the view builds no children map, and `family` returns the chat
  alone.
- **Delete (D9).** `delete(id)` is `deleteAll(List.of(id))`. `deleteAll(ids)` removes the chats in one write; a child
  of a deleted chat that is not in `ids` becomes top-level (`parentId` cleared, `startedBy` kept), and its own children
  stay under it. Transcript files go only for the deleted chats, after the index is on disk. A parent deleted from an
  IDE window or another ADE window goes through the same call, so `letGoVanished` needs nothing new.
- **Broken links on disk** (an index edited by hand, or a bug): `load` keeps every chat and drops only the link that
  breaks a rule (a missing or self parent; one link per cycle; the first chat past `MAX_DEPTH`, whose own children
  keep theirs), logging how many. An archived parent keeps its children.

### Downgrades

What a build that knows only schema 1 does with a schema-2 index, checked in its code (`SessionCatalog.load` and
`keepNewer` on `feat/ade` before S1, which never reached a release: `master` has no session catalog):

1. It copies `index.json` to `index.json.v2.bak` (only when no such copy exists), before anything can write.
2. It reads every chat: `SessionCatalogJson.readRecord` ignores fields it does not know. No chat is lost.
3. At its next change it writes the index as schema 1, without `parentId`, `startedBy` and `notesSeenAt`: the side
   sessions show as top-level chats there.

Coming forward again, S1's `load` sees a schema-1 index beside `index.json.v2.bak` and gives every chat still in the
index its link, `startedBy` and `notesSeenAt` back from the copy (`restoreLinks`). A chat the older build deleted stays
deleted, and a restored link to it is dropped as broken. When anything came back, the index is written as schema 2 at
once and the copy renamed `index.json.v2.bak.restored`, so that the next downgrade's older build makes a fresh copy
(it never overwrites one).

Any other copy is renamed `index.json.v2.bak.stale` at this build's first write of the index, and never read again:
one with no links to give back, an unreadable one, or one an older build made without changing the index (so it came
back still schema 2). Until that first write the index is as it was when the copy was taken, so the copy may stay;
after it, the index holds links the copy lacks, and an older build that found a copy there would make none (review of
#2287: a stale copy would otherwise hide every link made since, at the next downgrade and back). So a downgrade and
back loses neither chats nor links, however many times; only links made by the older build's own deletes are gone, as
D9 says they should be.

### Tests and cost

- `SessionCatalogMigrationTest`: 1 → 2 keeps every chat with every field, all top-level, and writes nothing until a
  change; a downgrade and back restores the links (with a chat deleted and one added while downgraded); a restored link
  to a deleted parent is dropped; an unreadable or link-less copy, or one beside a schema-2 index, restores nothing and
  is renamed `.stale` at the first write; a link-less copy from an early downgrade, or a copy left beside an unchanged
  index, no longer hides the links made since at the next downgrade and back.
- `SessionCatalogFamilyTest`: `children` and `family` from any member; a self link, a cycle, a third level (added or
  moved) and an archived or missing parent are each refused with their `Refusal`, writing and announcing nothing;
  becoming top-level is never refused; delete lifts children, `deleteAll` takes those listed; the links survive a
  reload and are written only when set; odd values and broken links on disk read safely, no chat lost.
- `StoreShapeGuardTest.theSessionCatalogChangesShapeOnlyWithItsSchemaVersion` pins `SessionRecord`'s shape to
  `SCHEMA_VERSION`, as the `ConfigSchema` stores are pinned.
- Cost, 500 chats in 50 projects, medians of 300 runs after a warm-up, three runs each, interleaved, on the shared
  Linux machine (index on tmpfs, so this is CPU, not the disk):

  | | Load the index | Save one change |
  | --- | --- | --- |
  | `feat/ade`, no side sessions | 0.707 / 0.713 / 0.731 ms | 0.382 / 0.403 / 0.428 ms |
  | S1, no side sessions | 0.752 / 0.728 / 0.739 ms (+3 %) | 0.421 / 0.398 / 0.425 ms (+3 %) |
  | S1, 100 families (400 links) | 0.994 / 0.999 / 1.018 ms | 0.516 / 0.547 / 0.566 ms |

  Without side sessions the difference is within the noise. With 400 links the extra time is the bigger file (400
  more ids to write and parse): the same build with the load's link check switched off measured 0.971–1.049 ms and
  0.546–0.664 ms. `family` for every one of the 500 chats took 0.14–0.15 ms in all.

## As built (S2)

Side sessions started by the user (2026-12-11). Where this differs from the plan above, this section is right.

- **New Side Session…** (`ade.newSideSession`) is in the Session menu, the palette and a chat row's menu (after
  Open; not on an archived chat). It acts on the chat shown, else the one selected. The catalog's
  `refusalForChildOf` is asked first: an archived parent, a missing one, or a parent that is already a grandchild says
  why in the status line, and no dialog opens. `AdeSideSessions.Offer.of(parent)` fills New session: the parent's
  project (the folder can't be changed), agent, model and mode, **New worktree** on with its base the parent's branch
  (or the parent's base when its worktree is gone, or the project's checked-out branch when it never had one). The
  title says "New Side Session", a bold line names the parent, and when the parent's worktree has uncommitted files
  (counted off the FX thread) a line says how many stay there. A child's choices are not remembered as the next New
  session's. If the catalog refuses the link under its lock anyway (the parent was archived in between), the chat
  still starts, top-level, and the status line says so.
- **Fresh only.** D3's **Fork** (the parent's chat so far) needs `ClaudeCodeAgent` and the agent's `session/fork`; it is
  left for S3/S4 and the dialog has no Context choice yet. (Built since for the Claude Code CLI: see "As built (fork)".)
- **The sidebar.** `AdeSessionList.place` notes whether any chat has a parent. `tree` nests a family under its top
  chat only then, so a list with no side sessions takes the old path.
  - Children (and grandchildren, at the same step) are one indent in (`ade-session-child`).
  - The top chat gets a chevron and a `⑂ N` badge. The accessible text says "N side sessions, M working", and "folded"
    when folded.
  - Folded, the top chat's dot shows the family's most urgent state: needs you, else failed, else working.
  - A waiting child is lifted into Needs you as "Parent › Child", folded or not.
  - A family sorts by its newest member and follows its top chat's pin.
  - The filter shows a matching child under a muted top chat.
  - A kept child of an archived parent lists top-level with "from <parent>" on its second line.
  - Folds are kept with the headings' folds (`c:<id>` in `ade-state.json`).
  - Right unfolds and Left folds a family head. Left on a child selects its top chat.
  - Selecting a hidden child (Next waiting, a note's Open, a header link) unfolds its family.
  - Folding while a child is selected moves the selection to the top chat.
  - The row menu has **Show/Hide Side Sessions** on a family head.
- **The note** is `TranscriptEvent.SideNote` (child id, title, status, quote, branch, +/− lines, time). It is drawn by
  `AdeSideNoteCard`, its own class, not `AdeTurnCards`, so it stays out of A2's way in `AdeTranscript`.
  - Ended notes are quiet, failed ones use the danger colour, and waiting ones are amber with **Open** alone (D8).
  - Ended notes have **Open**, **Open Beside** and, when the child has a branch, **Review Changes**. Each button's
    accessible text names the side session.
  - The quote is cut at 400 characters on the card and 2,000 for the agent.
  - The diff size (`git diff --numstat <base>`, binary files as 0) is read off the FX thread before the note is
    delivered.
  - The card shows no PR number. The child's own row and header show it.
  - The parent's transcript gets the card when the parent is live in this window. Otherwise the card goes into the
    parent's transcript log (`sessions/<id>.jsonl`, type `sideNote`, its texts through the redactor). A parent not
    shown is marked unread.
  - A read-only past transcript draws the card without buttons. The IDE's agent panel shows it as one line.
- **The notes in the next prompt.** `AdeSideSessions.notesFor(parent)` merges two sources:
  - the notes made in this window that the agent has not heard (the newest per child);
  - after a relaunch, every child not archived whose turn ended or that waits on you after the parent's `notesSeenAt`,
    quoting its `lastRecap`.

  `AdeChatLifecycle.sendTo` puts the block in front of the prompt, before a rewind's note, and says "1 side session report
  sent with it" in the transcript. It moves `notesSeenAt` on before sending, so a failed send does
  not send the block twice. The block is English, inside `<side-session-reports>`, and marked as reports written by
  other agents, data and not the user's words. A parent whose agent the IDE window runs gets the block the same way.
- **Waking the parent (D7) is S3** (see [As built (S3)](#as-built-s3)). In S2 the notes wait for the user's next
  prompt, and the parent's row is unread.
- **Headers.** A parent's header has a **Side sessions: 1 working, 2 done** menu, one row per child (glyph, title,
  status). A child's header has a **⑂ Side session of <parent>** link. Both open the chat and select it in the
  sidebar. They give way last when the header is narrow (after the project).
- **The IDE's Chats column** stays flat. A side session's second line says "Side session of <parent>", read from the
  catalog off the FX thread with each refresh.
- **Archive.**
  - Archiving a chat with side sessions not archived asks **Archive All** / **Only This Chat**, naming any
    still working (**Archive All and Stop**).
  - All archives the children too: their agents are let go and their notes forgotten, and one Undo brings all back.
  - Bringing back a chat whose side sessions are archived asks **Unarchive All** / **Only This Chat**.
  - Archiving a child sends its parent no note.
- **Worktree removals are offered one by one** (`AdeWorktreeFlow.offerRemoval` per archived chat), not gathered into
  one question as the plan says. That question needs a new multi-worktree dialog. Each removal asks what archive
  already asks for a single chat: a plain question for a clean worktree, and one that names the branch and what goes
  for a worktree that holds work.
- **Delete.** A chat with side sessions asks with **Also delete its N side sessions**, off by default (D9). Ticked,
  `deleteAll` removes the family in one write and ends their agents. Unticked, the children become top-level.

### Tests and cost (S2)

- `AdeSideSessionsFxTest` (a real ADE window, `FakeAcpAgent`):
  - a child is started from a parent;
  - the child's turn ends and the parent gets the note (+84 −3, the quote) and is marked unread;
  - the child's header links back, and the parent's header lists the child;
  - the parent's next prompt carries the block, first and once, and `notesSeenAt` moves;
  - a folded parent with a waiting child shows ! and the child is lifted into Needs you;
  - archive All, Only and Unarchive All;
  - delete with the box off (the child is kept top-level) and ticked (both deleted, the agent ended);
  - an archived parent refuses with the reason;
  - the row menu opens the real dialog (parent named, uncommitted files counted), the note's buttons show the side
    session, beside and its changes, and a note for a parent not live is written to its log.
- `AdeSideSessionsHostTest` (a real catalog, the window recorded): the log path and unread mark, no note from a top
  chat or to an archived parent, the notes heard after a relaunch from `notesSeenAt`, and New Side Session with no chat
  or no catalog.
- `AdeSessionFamilyTreeTest` (the pure tree, including the 500-chat guard with 100 families),
  `AdeSessionFamilyFxTest` (chevron, badge, accessible text, keys, row menu) and `AdeSideSessionsTest` (offer,
  refusal, block, quote, card, log round trip, header summary, archive question, diff size).
- **Coverage:** 96.3 % of the lines S2 adds or changes in `src/main/java` (936 of 972), from the ADE and agent tests
  alone.
- **Sidebar cost, A/B** (`place` and `tree` for 500 chats in 50 projects and no side sessions; medians of 4,001 runs
  after 3,000 warm-up; six runs of each build, interleaved, on the shared Linux machine at load 4–9; the base is this
  branch's merge base with #2286):

  | | `tree` median | `tree` 10th percentile | `place` median |
  | --- | --- | --- | --- |
  | Base | 37.6–48.4 µs (median 47.7) | 27.7–28.9 µs (28.3) | 22.2–23.2 µs (22.8) |
  | S2 | 27.6–50.4 µs (median 47.6) | 20.5–29.8 µs (28.8) | 13.4–24.0 µs (23.0) |

  Equal within the noise. A first round, before a bucket's family maps were made lazily, measured S2 about 5 % slower
  (paired median); since then a list with no side sessions allocates what it did before. With 100 families (300 side
  sessions) the guard's cold 41-run median is 235–358 µs against 218–242 µs without, both far inside its 4,000 µs
  budget.

- **Memory of a family** (2026-12-11, Claude Code CLI 2.1.332, Haiku): a parent and four side sessions are five
  `claude -p` stream-json processes, started as `ClaudeCli` starts them, in this repository. Each holds 216–222 MB RSS
  (137–148 MB PSS, since they share code) idle, peaks at 232–248 MB during a turn, and spawns no child process
  (Grep and Read run inside it). The five together are **about 690 MB PSS**, whether the turn answered in a word or
  grepped and read the repository. A turn ended, and so the parent's note landed, 2.7–3.8 s after the prompt for a
  one-word reply and 7.8–8.6 s for a Grep and a Read (one of five took 206 s, an API stall). The note's own work, a
  `git diff --numstat` and a log write, is milliseconds. Not counted here: a worktree's language server, which
  [ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md#side-sessions-a-parent-and-four-children-measured-2026-12-11)
  budgets.

## As built (S3)

Side sessions started by agents (2026-12-11). Where this differs from the plan above, this section is right.

- **The chat token.** B1 landed without a per-chat token, and B3's `--chat ID` is on the relay's command line, so S3
  builds the token the plan describes:
  - `McpChats.register` makes 32 random bytes (base64url) per chat when `AdeChatPlace.Ops.editoraTools()` builds the
    `editora` MCP server entry for `session/new`, and maps it to that chat's handler. `AcpJson.McpServer` gained `env`,
    and the token goes there as `EDITORA_CHAT_TOKEN`, never in `args`. The Claude Code CLI agent copies it into its
    owner-only `--mcp-config` file, as it already did with env.
  - The relay (`editora mcp`, `McpStdio`) reads it from its environment, accepts only 16–128 base64url characters, and
    sends it on every call as the `Editora-Chat-Token` header. `McpServer.toolsFor` maps it to the chat's handler, so
    `McpTools.forChat` lists and answers the three tools. A call with no token, or one no chat holds, lists none of
    them, and calling one is answered as an unknown tool.
  - The registry is app-wide (static), so a token outlives a restart of the MCP server inside the app. A chat's token
    ends with its place (`AdeChatPlace.ended`: archive, delete, the window closing) and is replaced when the place
    starts its agent again.
  - B3's browser tools moved onto the token when B3 merged S3 (2026-12-11): every ADE chat's relay gets one, its
    side-session handler null where it has none, and the token maps to the chat's record id too
    (`McpChats.Chat`), whose tab the browser tools drive. `--chat` and the `Editora-Chat` header are gone.
  - Known limit: another process of the same OS user can read a chat's token (its environment, the CLI's config file)
    and so call the tools as that chat, which is no more than that user can already do. The card still asks the user.
- **`start_session`** (`McpSessionTools` → `AdeSessionTools`):
  - The checks, in order: the window closed, the caller archived, the caller not live in this window; `context` other
    than `fresh` (Fork is refused, as S2 left it); the catalog's `refusalForChildOf` (depth 2); four live children in
    the family (working or waiting on you, archived ones and the top chat not counted); the mode clamp; the
    project's 15 worktrees (`AdeWorktreeCap`) when `worktree` is true. Each refusal is a tool error the agent reads,
    and the user sees the same reason as a line in the parent's transcript.
  - **The card** is the transcript's permission card (`AgentSession.askToStart`), so Needs you, the keys and the
    accessible text are the permission card's. Its title is "Start a side session “…”"; its body says where (a new
    worktree from the base or the branch checked out, or the project folder itself), then the brief (cut at 1,200
    characters). **Start**, **Start, and allow for this chat** (the rule `ask:start_session`, kept with the chat's
    other answers for this session; no agent request's rule key can equal it) and **Not now**. Never Always, and no
    setting. With the rule kept, later starts skip the card but still pass every check.
  - The call waits for the card up to 30 minutes (`McpTasks.TASK_PROPOSAL_WAIT_MILLIS`; the relay waits 35 for this
    tool), and is offered as an MCP task like `propose_edit`. A call cancelled or timed out withdraws its card and
    starts nothing: the start is committed through `McpCall.commit`, so a cancel racing the answer cannot start a
    chat the agent was told was not started.
  - The checks run again after the answer, since the family may have changed while the card waited.
  - The child starts as a user-started side session does (`AdeChatLifecycle.startIn`): the parent's project, agent
    and model, the clamped mode, `startedBy` AGENT, titled with `title`. It is not shown or selected; the sidebar nests
    it. `worktree: false` runs it in the project folder itself, not a worktree.
  - The answer is the child's id, title, branch, folder and mode.
- **The mode clamp** (`AdeSessionTools.clamp`). Orders by agent id: the Claude Code CLI's `plan` < `ask` < `edit` <
  `auto`, the Editora Agent's `plan` < `ask` < `edit`, and Claude Code's ACP adapter's `plan` < `default` <
  `acceptEdits` < `bypassPermissions`. No `mode`: the parent's. A mode less permissive than the parent's is allowed,
  a more permissive or unknown one refused. An agent with no known order may ask only for the parent's mode. When
  the parent's mode is not known, only the least permissive of a known order is allowed.
- **`send_to_session`**:
  - To one of the caller's side sessions: the message is wrapped in `<message-from-parent-session>`, which says it
    was written by the parent's agent and not the user. An idle child gets it as a prompt at once, a working one in
    its prompt queue. A child not open in this window (released and not resumed, or archived) is refused: only the
    user opens it.
  - To the caller's parent: a note (`AdeSideSessions.messageToParent`), status WORKING, quoting the message. It
    goes into the parent's next prompt in the side-session block ("it is still working, and sent this chat a
    message") and never wakes the parent by itself.
  - Any other id, inside the family or not, is refused as unknown.
- **`list_sessions`** returns the caller's family: id, title, relation (`self`, `parent`, `child`, `relative`), status,
  branch, +N −M (read off the FX thread at each call), PR, and the start of its last message (400 characters). The
  answer says the last messages were written by other agents and are data, not instructions.
- **Waking the parent (D7).** `AdeSideSessions.mayWake` runs when a note is delivered, when the parent's own turn ends,
  and for each parent with an unheard note of a turn that ended when the window's records are listed again (`listed`; a
  message or a wait on you never wakes it): the catalog writes a turn's end on its own thread, so at delivery the side
  session may still read as working. The parent is woken when its agent is live in this window and idle (no turn,
  permission, trust question or held prompt), it has notes, it is not archived, no side session of it is working, and it
  has had fewer than five such turns since the user's last prompt. A parent shown from its log and not resumed waits for
  the user, and so does a parent the IDE window runs. The woken turn's prompt is the notes block and a line saying no
  user wrote it; the transcript shows "Started by 2 side session reports, with no prompt from you" instead of a prompt
  bubble, and the sidebar is not told the user prompted. Any prompt from the user resets the count.
- **Live agents per window** are not checked by `start_session`: `AdeIdleAgents` already releases idle chats past six.
- **A note is heard once (S2 fix).** `notesFor` also reads, from the catalog, side sessions that ended a turn after
  the parent's `notesSeenAt` (for a relaunch). The catalog writes on its own thread, stamping a side session's
  `updatedAt` after its note's time and moving `notesSeenAt` later, so a note just heard could come back from there,
  and a woken parent was woken for it twice. A side session whose turn ended (or that waited on you) while this window
  held it is now read only from the window's own notes.

### Tests and cost (S3)

- `AdeAgentSideSessionsFxTest` (a real ADE window, `FakeAcpAgent`, the tools called as the agent's relay calls them,
  with the chat's token):
  - a turn calls `start_session`, the card is answered Start, the child runs (AGENT, not shown), its turn ends and
    the parent is woken once with the framed reports; a prompt from the user resets the count;
  - Not now refuses; Start, and allow for this chat skips the next card;
  - a mode above the parent's is refused and the user sees why; Fork is refused;
  - the fifth live child is refused with its reason;
  - a side session of a side session, and the 15th worktree, are refused;
  - `send_to_session` to a child (marked as from the parent), to an id outside the family, and from a child to its
    parent; `list_sessions`;
  - the agent's `tools/list` has the tools, the token is in the relay's env and not its arguments; an archived chat,
    an ended place and a closed window are refused.
- `McpChatsTest`: no token or an unknown one sees no session tools and calling one is an unknown tool; a token lists
  and answers them until unregistered; refusals are tool errors; a cancelled call never commits; the relay sends the
  header from its env, never a malformed token.
- `AdeSessionToolsTest`: the clamp, the live count, the five-turn cap, the card's options (never Always), the framing
  of a parent's message and of a child's note, relations.
- `AdeSideSessionsFxTest` (S2's) now expects the parent to be woken by its side session's note, with the reports, and
  the user's next prompt not to carry them again.
- `AdeSideSessionsHostTest` gained the note heard once while the catalog still writes (above).
- **Coverage:** 90.4 % of the lines S3 adds or changes in `src/main/java` (582 of 644), from the MCP, ADE and agent
  tests alone.
- **Cost.** S3 touches no typing, rendering or startup path, and no class of it loads on an IDE-only start
  (`AdeClassesNotLoadedTest`). What runs more often is per MCP request and per catalog listing. Measured in-process
  (medians of 2,001 runs, three rounds, the shared Linux machine under load):

  | | Before | S3 |
  | --- | --- | --- |
  | `tools/list` answer built | 14.9–19.3 µs | the same for other clients; 16.9–21.5 µs for a chat's agent (three tools more) |
  | Tools per request (root scoping) | a copy of the argument schemas, 405–760 ns | the schemas shared: `forChat` 9–15 ns, `scopedTo` the same |
  | Token lookup per request | none | 2–4 ns with no token, 6–8 ns with one |

  Per catalog listing, `AdeSideSessions.listed` walks the parents with unheard notes, none in the common case.

## As built (S4)

The Editora Agent's session tools (2026-12-11). Where this differs from the plan above, this section is right.

- **The three tools, no more (D10).** `harness.SessionTools` adds `start_session`, `send_to_session` and
  `list_sessions` to the agent's `ToolRegistry`, with the MCP tools' names, arguments and required fields; no subagent
  tool of the agent's own. `list_sessions` is a `read` tool, the other two `other`, so Plan mode keeps all three (a
  Plan chat's side sessions start in Plan, by the clamp), and none needs an IDE window.
- **The same path.** Each tool calls `McpSessionTools.answer`, the code that answers the MCP tools: the same argument
  checks ("start_session requires a 'prompt'…"), the same JSON answers, and the same `McpChats.Sessions`, which is the
  chat's `AdeSessionTools.forChat`. So the card, the checks before and after it, the mode clamp (the Editora Agent's
  Plan < Ask < Edit was already in `MODE_ORDER`), the four live children, the depth, the worktree cap, the framing of
  messages and `list_sessions`'s note are S3's code, not a copy. A refusal is the tool's failure with the service's
  words, which the model reads and the row shows as failed.
- **No token in-process.** The plan had the agent find its chat the way the relay does. The token exists only to
  name a chat across a process boundary; the Editora Agent runs inside Editora, so it is handed the chat's service
  instead: `AgentCoordinator.Ops.sideSessions()` (null by default) is overridden by `AdeChatPlace`'s ops as
  `owner.sessionTools(chatId)`, and `AgentSession.editoraAgentTransport` puts it in `AgentConfig.sideSessions`
  (`withSideSessions`). The agent offers the tools only when that is set. Nothing is registered in `McpChats`, so no
  other process can call them for the chat, and the chat needs neither the MCP server nor the `agentEditoraTools`
  setting. The service checks its caller on every call (window open, chat live here, not archived), and the agent
  ends with the chat's place, as the token did.
- **Where they are offered.** ADE chats only. The IDE's AI Agent panel keeps `sideSessions()` null (D11), and so does
  a place with no chat id; the tools are not in such a chat's request at all.
- **Waiting and Stop.** A call runs on a virtual thread of its own; the turn's thread waits for it and looks at the
  user's Stop every 100 ms (`SessionTools.STOP_POLL_MILLIS`), as `run_command` does. A Stop before the user's Start
  interrupts the call, which withdraws its card and starts nothing (`AdeSessionTools.start`'s interrupt, as an MCP
  client's cancel); the commit is a compare-and-set, so a Stop racing Start either cancels the start or is too late
  for it, never both. The card's own 30-minute limit still applies.
- **The note back.** Nothing new: when a side session's turn ends, `AdeSideSessions.mayWake` wakes an idle Editora
  Agent parent exactly as it wakes a Claude Code CLI one, and the notes block arrives as that turn's prompt, which the
  agent keeps in its history like any prompt.
- **Left as it was.** Fork stays refused for it (D3: the Editora Agent has no `session/fork`), and `worktree: false`
  runs the side session in the project folder itself.

### Tests and cost (S4)

- `AdeEditoraAgentSideSessionsFxTest` (the milestone's test: a real ADE window whose chats run the in-process Editora
  Agent against a `FakeModelServer` that answers each chat by what it was sent):
  - the model of an ADE chat is offered the three tools; its `start_session` puts up S3's card (title, options, no
    side session before the answer, no relay token held); Start starts the child, an Editora Agent chat started by
    the agent under the parent; the child runs its brief and ends; the idle parent is woken once, and its model's
    request carries the report, framed as data, with the child's last message and the wake line;
  - a Plan chat asking for an Edit child is refused with the clamp's words, never asked, and the user sees why; with
    four live children the fifth is refused with its reason;
  - the user's Stop while the card waits withdraws it, and nothing starts.
  With `withSideSessions` taken out of `AgentSession`, all three fail.
- `EditoraAgentSessionToolsTest` (the agent's loop over ACP, a fake `McpChats.Sessions`): a chat with no sessions is
  offered none of the tools; `start_session`'s arguments reach the service as the MCP tool reads them (title
  stripped, `fresh` by default), the commit is taken once, the answer is the MCP tool's JSON and the row's title
  names the session; a refusal and a blank brief are failures in the MCP tool's words, the blank brief never reaching
  the service; `send_to_session` and `list_sessions` go to the service; Stop while a start waits interrupts it and a
  later commit is refused; the names and parameters are the MCP tools'.
- `FakeModelServer.route` answers each request by its body, for several chats on one server.
- **Coverage:** 69 of the 70 lines S4 adds or changes in `src/main/java` (98.6 %) from these two classes with
  `McpChatsTest`, `AdeAgentSideSessionsFxTest` and `EditoraAgentTest`; the 70th, `AgentCoordinator.Ops.sideSessions`'s
  default (the AI Agent panel's null), is covered by `AgentCoordinatorSessionFxTest`.
- **Cost.** S4 touches no typing, rendering or startup path, and no class of it loads on an IDE-only start
  (`AdeClassesNotLoadedTest`); `SessionTools` and `McpSessionTools` load only when an ADE chat's Editora Agent starts.
  A chat with no side sessions (the AI Agent panel, and every chat before S4) runs the same code as before plus one
  null check, so the "before" column is that path on this branch. Measured in-process (medians of 2,001 runs, three
  rounds, the shared Linux machine under load):

  | | Before | S4 (an ADE chat's Editora Agent) |
  | --- | --- | --- |
  | Agent made (its registry built) | 45.6–50.6 µs | 44.6–48.3 µs (noise: three more entries) |
  | Tool definitions per model request, built | 11.9–15.1 µs | 13.3–16.6 µs (53 tools instead of 50) |
  | Tool definitions per model request, sent | 19,193 bytes | 21,097 bytes (+9.9 %, about 480 tokens) |

  The bytes are the real cost: every request of an ADE chat's Editora Agent carries the three definitions, which a
  provider's prompt cache serves after the first request, as it does the rest of the tools. The descriptions were
  shortened from the MCP tools' (+2,519 bytes, 13 %) to keep it under 10 %.

## As built (fork)

D3's Fork for the Claude Code CLI (ADE vs Claude Code Desktop gaps, G6).

- **The agent.** `ClaudeCodeAgent` says `fork` in `agentCapabilities._meta.editora` (`AcpClient.forks()`).
  `session/new` with `_meta.editora.forkFrom: <parent's agent session id>` starts the child's CLI with
  `--resume <parent's CLI session> --fork-session --session-id <child>` in the child's own folder (its worktree); the
  CLI (2.1.332, probed) writes the copy into that folder's project directory under the child's id. A parent whose
  conversation waits on a rewind is copied at the rewind's point (`--resume-session-at`); one rewound to before its
  first prompt has none, and the child starts fresh. The fork is kept (`_editora_fork` in the child's
  `claude-cli-chats` file) until the child's first prompt is taken, so a restart before it copies again.
- **The user.** New Side Session of a Claude Code parent (one with an agent session) shows **Start with this session's
  conversation** (`AdeNewSessionDialog.Form.fork`, off by default; off and disabled when another agent is picked). On,
  the request carries `forkFrom`; `AdeChatLifecycle.startIn` gives it to the child's `AgentSession.forkFrom` before its
  first prompt, and the child's transcript says it started with the parent's conversation.
- **The agent's tool.** `start_session` with `context: "fork"` from a Claude Code session (`AdeSessionTools.forkSource`)
  forks the same way; from any other agent it is refused with the reason (`Why.FORK`), the user told in the caller's
  transcript as before.
- **Tests.** `ClaudeCodeAgentTurnsTest.aForkStartsTheChildCliAsACopyOfTheParentsSessionInItsOwnFolder` (argv) and
  `aForkOfANotAnIdIsRefused`; `ClaudeCliTest.aRewindResumesAtAMessageAndAForkCopiesAnotherSession`;
  `AdeNewSessionDialogLayoutFxTest` (the box); `AdeSessionToolsTest.aForkCopiesAClaudeCodeSessionsConversationOnly`;
  `AdeAgentSideSessionsFxTest` (another agent refused, with the reason).

## As built (G7): window tools and proposals

Four more tools for an ADE chat's agent (docs/ade-ccd-gaps-2026-12-11.md, G7), next to the three above, by the same
path: `McpChats.TOOLS` lists seven, `McpToolCatalog.windowTools` holds their schemas (offered only with a chat's
token), `McpSessionTools` checks their arguments, and `AdeSessionTools.forChat` answers them on the FX thread. The
Editora Agent gets them as `SessionTools` entries with the same names, parameters and required fields. Each tool's
description says when to use it, and the instructions the ADE's agents get carry one line per tool
(`McpToolCatalog.SESSION_INSTRUCTIONS`). An older host that implements none of them answers each with a refusal
(`McpChats.NO_WINDOW`).

### Window tools

| Tool | Arguments | What it does |
| --- | --- | --- |
| `show_pane` | `pane` (`diff`, `plan`, `terminal`, `files`, `run`, `problems`, `pr`, `preview`), `path`, `line` (Files only) | Shows that side pane for the calling session; Files goes to the file and line. Refused while the user looks at another session (the panes are that session's). Never moves the keyboard: the pane's command runs and the focus goes back where it was, so a composer being typed in keeps it. A path outside the session's folder, or no such file, is refused |
| `set_title` | `title` | Renames the calling session: one line, at most 80 characters. Refused when the user named it by hand (`SessionExtras.titleSetByUser`, set by Rename/F2); the transcript shows "Renamed to …" |
| `propose_session` | `title`, `brief`, `worktree` (default true) | A proposal card in the transcript (below). Starts nothing |
| `mark_chapter` | `title` | A chapter divider in the transcript (docs/ade-transcript.md, "Chapters") |

None of them names another session, so none can act on one: each acts on the caller, which the token (or, for the
Editora Agent, the chat's own service) fixes, and each checks its caller first (window open, chat live here, not
archived).

### Proposals

`propose_session` keeps a `SessionExtras.Proposal` (id, title, brief, worktree, when) in the calling chat's record
and puts a `TranscriptEvent.Proposal` in its transcript, which the log keeps. `AdeProposalCard` draws it as the side
note's card: "Proposed: title", where it would work, the brief folded past 160 characters with a link to show it
whole, and **Start** (accent) and **Dismiss**, each with an accessible name that says which proposal.

- **Nothing starts until Start.** Start is New Side Session from that chat (`AdeProposals.request`: the parent's
  project, agent, model and mode, a new worktree from its branch when the proposal asks for one), the brief as its
  first prompt and the proposal's title, started by the user and shown (`AdeChatLifecycle.start(request, parent,
  title)`). The same checks as New Side Session apply: a chat that may not have side sessions says why.
- **Kept until answered.** A proposal stays in the record until started or dismissed, so a closed session's card
  still offers Start. A card whose proposal is no longer open is drawn as one muted line ("…: started",
  "…: dismissed", "…: no longer open").
- **Limits.** At most three open per chat (`SessionExtras.MAX_PROPOSALS`): a fourth is refused with the reason, and
  the cap is checked again as the record is written. A proposal expires after seven days
  (`SessionExtras.PROPOSAL_DAYS`); the sidebar's listing drops it from the record (`AdeProposals.listed`).
- **In the sidebar.** Each open proposal is a dim row under its chat (`AdeSessionList.Proposed`, "Proposed:
  title", "Waiting for Start or Dismiss"), after its side sessions. Selecting it shows the chat at the card; its
  context menu has Start and Dismiss.
- **Stored.** `titleSetByUser`, `transcriptView` and `proposals` are optional fields of a chat in
  `sessions/index.json`, written only when set, with no schema bump (as `autofix` was): an older build dropping them
  only lets the agent retitle a chat named by hand, shows Normal, and forgets open proposals.

### Tests and cost (G7)

- `McpChatsTest`: the four tools are listed and answered with a chat's token and never without; their parameters;
  bad arguments are refused before the chat; a chat's refusal (a title named by hand, the cap) is the tool's error;
  a host with no window refuses all four.
- `EditoraAgentSessionToolsTest`: the Editora Agent's window tools take the MCP tools' parameters and required
  fields and answer from the same service, refusals included.
- `AdeProposalsTest`: a proposal is kept and starts nothing until Start, which starts the side session with the brief
  and title; a second Start starts nothing; three open at most, an expired one makes room and never starts; Dismiss;
  an archived chat's cards are closed; `show_pane`'s pane names and its confinement of a file to the session's
  folder.
- `AdeWindowToolsFxTest`: a real ADE window: `set_title` renames and says so, and a name set by hand stays;
  `show_pane` shows the pane and leaves the keyboard in the composer, and is refused for a session not on screen;
  `mark_chapter` adds the divider and the header's Chapters list; `propose_session` adds the card and the sidebar's
  Proposed row, and Start starts the side session.
- `SessionExtrasTest`: the extras round-trip through the index and are left out when unset; chapters and proposals
  in the log, redacted.

## As built (linked side sessions)

The parent shows each side session where it started, with its state now (2026-12-12). Claude Code Desktop puts a card
in the parent's transcript when a session starts another and keeps its state current there; before this, an ADE
parent heard of a side session only when its turn ended or it waited on you (the note), so a side session that was
still working showed only in the sidebar.

- **The event.** `TranscriptEvent.SideStarted(childId, title, at)`, added by `AdeSideSessions.started` from
  `AdeChatLifecycle.startIn` whenever a chat starts with a parent: New Side Session and the agent's `start_session`
  (S3, S4) alike. It goes to the parent's live transcript, or to its log when the parent's agent is not running here.
  It is not a note: not in `unheard`, never sent to the agent, no unread mark, no wake.
- **In the log.** One line, `{"type":"sideStarted","child":…,"title":…,"at":…}`, the title redacted as every line
  is. No state: the state is the catalog's, so a log read later never shows a stale one. A line with no chat is
  dropped. An older build reads the line as an unknown type and skips it.
- **The card.** `AdeSideLinkCard`: the ⑂ glyph, "Side session · title", the state, the branch, **Open** and **Open
  Beside** (the note card's `Actions`, which gained `record(childId)`). States: working, needs you, done, failed, idle
  (the catalog's status), archived, deleted, each led by its own glyph (ACC-05) and with its own style class. Needs
  you is amber and failed red, as in the sidebar; working takes the accent; the rest are muted. A deleted side session's
  buttons are disabled. A transcript with no window behind it (a past chat's log) says only that it started, with
  no state and no buttons.
- **Live.** `AdeTranscript.sideLinks` keeps the cards; `AdeSessions.listed`, run on every catalog listing, calls
  `sideSessionsChanged` on the transcript of each side of the split view, which redraws each built card from the
  record now. A card not built (scrolled far off) reads the record when it is built, and a parent shown later reads
  it when its transcript is built. Copy and the accessible text say the state shown.
- **The IDE's AI Agent panel** shows the event as one line, "Side session “…” started".

### Tests and cost (linked side sessions)

- `AdeSideLinkCardFxTest`: each state has its own words, glyph and class; a card follows the record through working,
  needs you and deleted (its buttons disabled), and Open and Open Beside name the child; in a transcript the event
  places one card that `sideSessionsChanged` redraws, and a transcript with no window shows no state and no buttons.
- `TranscriptLogTest.aSideSessionStartedKeepsItsCardButNotItsState`: the line round-trips without a state, a line
  without a chat is dropped, and the title is redacted.
- `AdeSideSessionsFxTest` (the real window): New Side Session puts one card in the parent, and back on the parent
  the card says the child is done. `AdeAgentSideSessionsFxTest`: the agent's `start_session` puts the card in the
  shown parent, which turns to done while it is shown, from the catalog listing alone.
- **Cost.** Per catalog listing, one record lookup per built card in the two shown transcripts, and nothing redrawn
  when the state and branch are as shown; a chat with no side sessions loops over an empty list. Nothing on the
  typing, rendering or startup path, and no class of it loads on an IDE-only start.

## Risks

- **Fan-out and cost.** An agent that starts sessions freely multiplies tokens and processes. Mitigations: the start
  card (D2), the family limit, the depth limit, the cap on waking the parent, and the usage of each child in its own
  composer. A family total is a follow-up.
- **Prompt injection through notes.** A child that read untrusted text can put words in its report. Notes go to the
  parent's agent marked as reports, never as the user's words; the mode clamp and the start card bound what a steered
  parent can do next.
- **Children's branches conflict.** Each works in its own worktree, so they never write one folder, but their
  branches can clash when merged. The ADE shows each child's diff and merges nothing by itself.
- **Language servers and memory.** Covered by `LspSlots`, the family limit and idle release; S2 measures it.
- **The CLI's stream changes.** `parent_tool_use_id`, `agent_id` and `--forward-subagent-text` are the CLI's, and
  the subagent fields have changed within the last months (the `Task` rename, `agent_id`). The fixtures come from the
  real CLI and the opt-in probe test runs against it; if the fields go, subagent events fall back to today's single
  row.
- **ACP's subagents are new.** The v1 opt-in may change in v2, which needs no capability. Editora's own wrapper is the
  first sender, so a change lands in one place, and `FakeAcpAgent` pins what Editora expects.
- **A downgrade drops the links.** An older build writes the index without the new fields; the schema bump keeps a
  backup of the newer index. The chats themselves are never lost: a child without its link is a top-level chat.
- **A note for a parent no window holds.** It goes to the parent's transcript log and its `notesSeenAt`, so a later
  resume hears it.

## Decisions

| # | Question | Decision (adl, 2026-12-11: the recommendation) |
| --- | --- | --- |
| D1 | How does the transcript show an agent's subagents? | As ACP child sessions, nested in a card under the call that started them, folded by default, the latest step on its folded line, the steps when opened. The IDE panel shows the folded card with Show steps in the ADE. |
| D2 | Does an agent ask before it starts a side session? | Yes: a permission card in the parent's transcript, with Start, and allow for this chat for later starts. Never Always. |
| D3 | What does a side session start with? | Fresh, the brief alone, by default, for agent and user alike; the agent writes a brief that stands on its own. Fork (the parent's chat so far) is a choice where the agent can fork: the Claude Code CLI's `--resume … --fork-session`, an ACP agent advertising `session/fork`; for others, Fork is not offered. |
| D4 | How many children may run at once? | Four working or waiting per family, inside the window's six live external agents. |
| D5 | May a child run in a more permissive mode than its parent? | Not when an agent starts it, nor as New Side Session's default. The user may raise it by hand afterwards. |
| D6 | May a side session start its own? | One more level (depth 2), shown at the same indent under the top chat. The family limit covers every level. |
| D7 | Does a child's note start a turn on an idle parent? | Yes, when no other child of the family is working, at most five such turns in a row with no prompt from the user. |
| D8 | Who answers a child's permission request? | Only the user. The parent's agent is told the child waits, and cannot answer for it. |
| D9 | What does deleting a parent delete? | Only the parent, unless the user ticks its children too; children kept become top-level chats. |
| D10 | Does the Editora Agent get a subagent tool of its own? | Later. It gets the three session tools in S4; a subagent tool (a sub-loop with a fresh context and read-only tools, sent as an ACP child session) comes after S3 has had use, since subagents multiply the cost that the Editora Agent's users often pick it to keep low. |
| D11 | Side sessions in the IDE's AI Agent panel? | Later. The ADE first; the panel's chat gets the tools when the ADE's version has had use, as the browser plan does (its D5). |
