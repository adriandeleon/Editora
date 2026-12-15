# ADE: what a developer wants from an agent and its harness (plan, 2026-12-13)

Status: plan only, nothing built. adl took all eight decisions (D1–D8) as recommended on 2026-12-13
([Decisions](#decisions)). Three docs it links
(`ade-ide-tools.md` #2398, `ade-debugger.md` #2408, `ade-acp-v2.md` #2396) are in open pull requests; the links work
once those merge.

adl asked what a developer wants from an agentic workflow, then asked for a plan to optimise the ADE for it. The
answer is in the companion page [What developers want from agents](https://claude.ai/artifact/3nhwQ1TRrGTYLkRb7aGjRM).
In short, the developer wants to hand work off, **spend as little attention as possible and get back something they
can trust**. The harness owes them control, visibility, steering, context, verification tools, parallelism,
continuity and low friction. The agent owes them judgment, scope, verification, honesty and good hand-offs.

This plan scores the ADE on master (`529be7c18`) against those wants and proposes twelve items (H1–H12) in four
phases. It does not repeat work that other plans own. See [What this plan leaves to others](#what-this-plan-leaves-to-others).

## The test for every item

Each item must **lower the attention a session costs, or raise how far its result can be trusted**. Ideally it does
both. An item that only adds something to look at fails the test. It also keeps the ADE's existing rules from
[ade-ide-tools.md](ade-ide-tools.md#the-rule-for-bringing-a-tool-over):

- scoped to the session
- a badge, never a popup
- Ask the Agent drafts and never sends
- free when hidden
- the agent's tool and the user's view agree

## Where the ADE stands

Two read-only audits of master gave this picture. File evidence is in the [audit notes](#audit-notes).

| Want | Today | Biggest gap |
| --- | --- | --- |
| Control and safety | Worktree per session, per-hunk Keep/Undo, Rewind, permission and `propose_edit` cards, `AcpFsGuard` | Bash edits and ACP agents that write to disk themselves skip Local History and change sets, so Undo and Rewind have nothing to restore. The agent can push or open a PR through its shell whenever the mode allows commands. |
| Visibility | Plan and Tasks panes, work lines, three transcript views, Diff pane scopes, Review mode, context ring, plan usage | Cost shows only in a tooltip. History pane is open (#2400). |
| Steering | Stop, queue, Send during turn, question cards, Rewind, fork | Steering, conversation rewind and fork work only for the Claude Code CLI. Edit-and-rerun takes two steps. There is no fork at a chosen message. |
| Context | LSP, diagnostics, tests, Git, terminal and browser tools; AdeRunNotes | **Editora's MCP server is off by default** (`Settings.mcpSupport = false`). The first-run checkbox is unchecked, so CLI and ACP chats get none of these tools. The Claude Code CLI never sees `AGENTS.md`. There are no ADE-wide standing instructions. |
| Verification | Tests, browser and Problems are reachable. Verification is asked for in prompt text. | Nothing checks at the end of a turn that the agent verified what it claims. The ADE has no debugger (T1, #2408). |
| Parallelism | Worktrees, the cap, state pills, side sessions, `AdeAttention`, Auto-fix | No per-project worktree setup (`.env`, dependencies, ports). No OS dock or taskbar badge. |
| Continuity | Catalog and JSONL transcripts survive restarts; search across sessions | Claude Code compaction is invisible. No decision or plan is kept for after it. The queue and prompt recall are lost on restart. |
| Low friction | Window opens in 293 ms, 1,000 streamed chunks in 781 ms, Ctrl+K, nine keymaps | Time from New session to the first token has never been measured. Commit, Merge and Review have no keys. |
| Agent behaviour | Recap and turn cards; the Editora Agent's loop guard (`Endurance`, warn at 3, stop at 5) | CLI and ACP agents have no loop detection, nothing flags edits outside the task, and nothing compares "tests pass" with `test_results`. |

The ADE is strongest at visibility and parallelism. The gaps are concentrated in three places:

1. Trust that holds for **every** agent, not only the Claude Code CLI.
2. Checks on **what the agent claims**.
3. Context that is **on by default**.

## The items

Sizes as in the earlier plans: S up to 2 days, M up to a week, L more. "Serves" names the want and whether the item
saves attention (A), builds trust (T), or both.

### Phase 1: foundations (unblock the rest)

#### H1. Editora's tools on for ADE chats in trusted folders · M · Context · A+T

- **Today:** the MCP server is off until the user turns it on through its security notice. The ADE first-run
  checkbox starts unchecked (`ui/AdeFirstRun.java:201`). Without it, CLI and ACP chats lose LSP, `test_results`,
  `terminal_read`, `browser_*`, the window tools and the recap instructions (`ui/AdeChatPlace.java:510`).
- **Change:** an ADE chat in a **trusted** folder gets the Editora tools by default. They come through a per-chat
  bearer token scoped to that chat's folder and revoked when the chat ends. The global server setting still governs
  outside agents and the IDE window. First run explains this in one line and has a switch to opt out. An untrusted
  folder keeps today's behaviour.
- **Risk:** agent access is a risk path, so the PR needs `adl-reviewed`. The reviewer checks that the token is
  scoped and revoked, that the server listens on loopback only, and that an untrusted folder gets nothing.
- **Cost:** the server already starts lazily. One token map per live chat.
- **Tests:** `AdeToolsDefaultTest` (trusted and untrusted folders, opt-out, the token revoked at chat end, a call
  outside the folder refused) and a settings migration test (an existing user's explicit "off" is kept).
- **Decision:** D1.

#### H2. Standing instructions every agent gets · S–M · Agent behaviour · A

- **Today:** only the Editora Agent reads `AGENTS.md` (`harness/SystemPrompt.java:113`). The Claude Code CLI gets
  `EDITORA_TOOLS_PROMPT` only when the MCP server is on. ACP agents get no Editora text, and the user has no place to
  write rules that hold in every session.
- **Change:** standing instructions in two places: **Settings ▸ ADE ▸ Instructions** (one text, every project) and
  an optional `.editora/agent.md` in a project. They go to:
  - the CLI by `--append-system-prompt-file` (`claudecli/ClaudeCli.java:392`, which already exists)
  - ACP agents as the MCP server's instructions plus a one-time note before the first prompt
  - the Editora Agent through `SystemPrompt`

  When a project has `AGENTS.md` and no `CLAUDE.md`, the CLI also gets a note to read `AGENTS.md`. The note points
  at the file and does not copy it.
- **Cost:** a file read at session start.
- **Tests:** `AdeStandingRulesTest`: each agent kind gets the text once, the project file wins over nothing and adds
  to the global text, and the `AGENTS.md` pointer appears only when `CLAUDE.md` is missing.
- **Decision:** D2.

#### H3. A number for time to first token · S · Low friction · A

- **Today:** nobody has measured how long New session takes to reach the agent's first token. A cold jdtls in a
  fresh worktree takes about 100 s (`docs/ade-lsp-memory-2026-12.md`), but the agent's own start was never timed.
- **Change:** a `PerfProbe` mode `ade-start` covers New session to process up, to ready, and to the first streamed
  token, with a fake agent and with the real CLI (opt-in). The result goes in the per-change table and the nightly
  perf job. Fix whatever is slowest on Editora's side, for example worktree creation, the tool handshake or Local
  History setup.
- **Cost:** none at run time.
- **Tests:** the probe itself, with a budget in `PerfBudgetFxTest` for the fake-agent path.

### Phase 2: trust that holds for every agent

#### H4. A checkpoint at every turn start, for every agent · M · Control · T

- **Today:** Undo and Rewind come from change sets and Local History. Those are filled by `fs/write_text_file`, by
  the CLI's PreToolUse hook on Write, Edit and MultiEdit, and by `propose_edit`. Bash edits (`sed -i`, codemods,
  `npm install`) and ACP agents that write to disk themselves (claude-agent-acp, codex-acp) leave no record.
- **Change:** at the start of each turn, snapshot the session's worktree with Git's plumbing. Write a tree from a
  private index (`GIT_INDEX_FILE` set to a file of the session's own, then `git add -A` and `git write-tree`) and
  keep a ref under `refs/editora/turns/<session>/<n>`. The user's index, stash and branch are untouched. Rewind and
  turn Undo fall back to that tree for any file the change sets don't know. The Diff pane's Last turn scope uses it
  too, so it is right whichever way the files changed. Refs are removed with the session.
- **Relation:** this complements ACP v2's before-write work (#2399, #2396), which still gives per-edit grain. H4 is
  the floor under every agent.
- **Cost:** the time `git add -A` takes on the worktree, off the FX thread, before the prompt is sent. Measure it on
  Editora itself; if it goes over 150 ms, snapshot only the files changed since the last turn (`git status
  --porcelain`). Ignored files are not covered. That is stated in the guide.
- **Tests:** `AdeTurnCheckpointTest` with a real repository in a temp folder: a Bash edit is rewound, a new file is
  removed on Rewind, an ignored file is left alone, the user's index is unchanged, and the refs are gone after the
  session is removed.
- **Decision:** D3.

#### H5. A gate on outward actions in every mode · M · Control · T

- **Today:** `AgentGuards` denies force-push, rebase and PR merge only while Auto-fix is on. In Auto or Edit mode,
  an agent's `git push`, `gh pr create`, `gh release` or `npm publish` runs like any other command.
- **Change:** an **outward** class of commands. The pure helper `AgentOutward` lists push, `gh`/`glab` PR, issue,
  release and merge commands, package publish and deploy CLIs, and sending mail. A command in it always becomes a
  decision-dock card, in every mode, unless the project allows that exact class ("Pushes to this session's branch:
  allow"). The default allows pushing the session's own branch and asks for everything else. ACP agents that run
  their own commands report them as tool calls; for those the card appears as a permission request where the agent
  asks, and otherwise as a flag on the turn.
- **Risk:** agent access, so the PR needs `adl-reviewed`.
- **Cost:** one prefix match per command.
- **Tests:** `AgentOutwardTest` (pure: each class, chained commands split, `git push origin HEAD:main` caught) and
  `AdeOutwardCardFxTest`.
- **Decision:** D4.

#### H6. "Not verified" on a turn that claims done · M · Verification, honesty · T

- **Today:** verification is prompt text only (`SystemPrompt.java:58`, `ClaudeCli.java:311`).
- **Change:** a pure helper `TurnEvidence` reads a finished turn's tool calls. It knows whether code changed, and
  whether a build, test, diagnostics or browser check ran after the last edit, with its result. From that the turn
  card gets one of three chips:
  - **Checked:** a passing check ran after the last edit
  - **Checks failed:** the last check failed
  - **Not verified:** code changed and no check ran after it

  When the agent's final text claims success ("tests pass", "fixed", "done") and the evidence says failed or not
  verified, the chip turns to the accent colour and the recap gets **Ask the Agent to verify**, which drafts the
  message and never sends it. Nothing blocks.
- **Agent side:** `test_results` already exists. The standing instructions (H2) tell agents that the chip exists.
- **Cost:** runs once per finished turn over its tool calls.
- **Tests:** `TurnEvidenceTest`, a table of transcripts: an edit with no test, an edit then a passing test, a test
  then an edit, a failing test with a "fixed" claim, and a docs-only change (no chip).
- **Decision:** D5.

#### H7. Stuck detection for CLI and ACP agents · S–M · Agent behaviour · A

- **Today:** only the Editora Agent has the loop guard (`harness/Endurance.java:38`, warn at 3, stop at 5).
- **Change:** share the rule as a pure `LoopWatch` over tool calls, for every agent: the same call three times, the
  same failing command three times, or twenty calls with no file changed and no new file read. The ADE doesn't stop
  a CLI or ACP turn by itself. The row goes to **Looks stuck**, which counts as needing the user, and the dock offers
  **Stop**, **Nudge** and **Let it run**. Nudge steers the CLI with the harness note `Endurance` uses; for ACP
  agents it queues the note.
- **Cost:** a small ring of recent calls per live chat.
- **Tests:** `LoopWatchTest` (pure) and `AdeLooksStuckFxTest` (row state, three actions).

#### H8. "Outside the task" in the ship track · S–M · Agent behaviour · T

- **Today:** `AdeTouchedFiles` marks the touched files. Nothing says which of them look unrelated.
- **Change:** before Commit, the ship track gets an **Outside the task** step, beside T8's Left behind. It lists
  touched files that are:
  - not named in the plan (when one exists)
  - formatting-only diffs
  - lockfiles and generated files
  - CI, build or release config
  - paths in the project's risk list, when it has one (`.github/risk-paths.txt` for Editora)

  Each row has **Undo file** and **Keep**. It warns and never blocks.
- **Cost:** reuses the change sets and runs when the ship track shows.
- **Tests:** `AdeOutsideTaskTest` (pure classification) and ship-track FX rows.

### Phase 3: long sessions and steering for all agents

#### H9. Compaction you can see, decisions that survive it · M · Continuity · T

- **Today:** a Claude Code compaction leaves no mark. The ADE only asks for the context usage again
  (`ClaudeCodeAgent.java:1618`). Nothing the user decided is kept for after it.
- **Change:**
  - A **Compacted** divider in the transcript, from the CLI's `system` message with subtype `compact_boundary`. The
    Editora Agent gets the same divider from `harness/Compaction`.
  - A per-session **Decisions** list, filled from answered question cards, decision-dock answers, plan approvals and
    pinned messages. The user can pin any of their own messages. After a compaction, the list (capped at 2,000
    characters) goes to the agent as a one-time note. The list is also shown in the Plan pane.
  - The prompt queue and prompt recall are saved with the session, so a restart doesn't lose them.
- **Cost:** a small JSON next to the session's JSONL, written when it changes.
- **Tests:** `AdeDecisionsTest` (capture, cap, note after compaction) and `ClaudeStreamTest` (the boundary event).
- **Decision:** D6.

#### H10. Edit and rerun, fork at a message · M · Steering · A

- **Today:** the hover menu's Edit only appends the prompt to the composer. Rewind and send takes two steps. Fork
  copies the whole conversation.
- **Change:**
  - **Edit and rerun** on any of the user's own messages: one action that rewinds files and conversation to before
    it, puts the text in an inline editor, and sends it on Enter.
  - **Fork from here** on any message: a new session in its own worktree, started from that point. For the CLI this
    combines `resumeAt` and `forkFrom`, which `ClaudeCli.Launch` already carries, and uses H4's checkpoint for the
    files.
  - For ACP agents both actions carry the earlier text as a note until ACP v2's fork and rewind arrive. The card
    says so.
- **Cost:** none until used.
- **Tests:** `AdeEditRerunFxTest` and `AdeForkAtFxTest` with the fake CLI.

#### H11. Worktree setup per project · M · Parallelism, low friction · A

- **Today:** a fresh worktree has no `.env`, no `node_modules`, no build output and no free port. This is rank 1 of
  [round 2](ade-ux-comparison-round2-2026-12-12.md#adopt) and still not built.
- **Change:** an optional committed `.editora/worktree.json` with:
  - `setup` and `teardown` commands
  - `copy` globs for ignored files (`.env*`)
  - a port range, given to each session as `EDITORA_PORT`

  Setup runs before the agent's first turn, as a step on the session's start screen, with its output in the Run
  pane. A failure still lets the session start, with the failure shown. Teardown runs when the worktree is removed.
- **Risk:** setup runs committed commands. It runs only in a trusted folder, and the first run of a changed file
  shows its commands and asks once.
- **Cost:** none at run time; setup is the project's own cost.
- **Tests:** `AdeWorktreeSetupTest` (parse, copy globs, ports handed out without overlap, a changed file asks again,
  teardown).

### Phase 4: attention

#### H12. Attention, measured and spent well · M · All · A

- **Notifications:**
  - The app icon's dock or taskbar badge counts sessions that need the user (macOS dock, the Windows taskbar
    overlay, and the Unity launcher entry on Linux where it is present).
  - An OS notification only for Needs you, Failed, Looks stuck (H7), and Done with a question.
  - **Since you left:** opening a session that changed while it was not shown puts one line at the top: N turns,
    files changed, a chip state (H6) and the pending decision.
- **Measurement:** a private, local **Attention** card in the Activity view, per week. Nothing leaves the machine.
  It counts:
  - prompts the user approved
  - time sessions waited on the user
  - interruptions and rewinds
  - "Not verified" turns
  - Looks stuck events

  This is how the plan is judged: the counts should fall release over release while the number of sessions stays
  the same.
- **Cost:** counters bumped on events, and one weekly file.
- **Tests:** `AdeAttentionStatsTest` and `AdeSinceYouLeftFxTest`.
- **Decision:** D7.

### Later

- **OS sandbox for agent commands** (bwrap or Landlock, Seatbelt, AppContainer), asking only to escalate. This is
  round 2's idea 11, size L. It reaches only the Editora Agent and Claude Code's own sandbox setting, because ACP
  agents run their own commands. H4 and H5 cover the most common harm first. Decision D8.
- **`/goal` mode:** a session that refuses to stop early without H6 evidence. Build it after H6 has run for a
  release.
- **New session from summary:** a fresh session seeded with a summary of this one plus its Decisions (H9).

## Order and parallel work

| Phase | Items | Notes |
| --- | --- | --- |
| 1 | H1, H2, H3 | H1 and H2 both touch the session-start path; build H2 on H1's branch, or one after the other. H3 is independent. |
| 2 | H4, H5, H6, H7, H8 | H4 first (H10 needs it). H6, H7 and H8 are pure helpers plus small UI and can run in parallel worktrees. H5 is a risk path, so give it its own PR for review. |
| 3 | H9, H10, H11 | H10 after H4. H9 and H11 are independent. |
| 4 | H12 | After H6 and H7, whose states it counts. |

One PR per item against `master`. Every PR adds strings to all the message catalogs, updates the user guide page it
affects in `user-docs/`, runs the per-change perf check, and runs the guard tests before each push. H1, H4 and H5
touch [risk paths](../.github/risk-paths.txt) and need `adl-reviewed`.

## What this plan leaves to others

- **Debugger in the ADE:** T1, [ade-debugger.md](ade-debugger.md) (#2408).
- **Untested changes, file history by turn, Files viewer navigation, cost per session:** T2, T3, T4 and T6 in
  [ade-ide-tools.md](ade-ide-tools.md). T2 is the coverage half of H6's "verified" and should land soon after it.
- **History pane:** #2400. **Git pane:** #2403.
- **ACP elicitation, before-write, cancel, the v2 migration:** [ade-acp-v2.md](ade-acp-v2.md) (#2396, #2399,
  #2407, #2415). Steering for ACP agents (H10's ACP half) waits on v2.
- **Remote sessions:** [ade-remote.md](ade-remote.md).

## Decisions

adl accepted all eight recommendations on 2026-12-13.

| # | Question | Decision |
| --- | --- | --- |
| D1 | Are Editora's tools on by default for ADE chats in trusted folders, through a per-chat scoped token, with the global MCP setting unchanged? | **Yes.** Most of the ADE's context and verification depends on them, and an opt-in that starts unchecked leaves most users without them. Untrusted folders and outside agents keep today's behaviour. |
| D2 | Where do standing instructions live? | **Both:** a global ADE setting and an optional `.editora/agent.md` per project, project text after global. The CLI gets a pointer to `AGENTS.md` when there is no `CLAUDE.md`. |
| D3 | Turn checkpoints as Git trees under `refs/editora/turns/…`? | **Yes.** It is cheap, it leaves the user's index, stash and branch alone, and it works for every agent. Ignored files are not covered, and the guide says so. |
| D4 | What does the outward gate allow by default? | **Pushing the session's own branch is allowed.** Every other outward action asks, in every mode, unless the project allows that class. |
| D5 | Does "Not verified" only mark the turn, or also send the agent a note? | **Only mark it, with a draft.** The user decides whether to send it. Revisit with `/goal`. |
| D6 | Can the user pin their own messages into Decisions, or only the answers the ADE captures? | **Both.** Pinning is one hover action, and the list is capped. |
| D7 | Keep local attention counters? | **Yes, local only, shown only in Activity.** They are how we know whether this plan worked. |
| D8 | The OS sandbox: plan it now, or after Phase 2? | **After Phase 2.** H4 and H5 cover the common harm sooner. A sandbox needs its own design doc per OS. |

## Audit notes

Evidence from the two audits (master `529be7c18`, 2026-12-13). Paths are under `src/main/java/com/editora/`.

- MCP off by default: `config/Settings.java:901`. First-run checkbox unchecked: `ui/AdeFirstRun.java:201`. Tool
  gate: `ui/AdeChatPlace.java:510-516`, `ui/WindowMcpSupport.java:129`.
- `AGENTS.md` read only by the Editora Agent: `harness/SystemPrompt.java:113-121`.
- CLI prompt file: `claudecli/ClaudeCli.java:311` (`EDITORA_TOOLS_PROMPT`) and `:392`
  (`--append-system-prompt-file`). Rewind and fork fields: `ClaudeCli.Launch` (`resumeAt`, `forkFrom`).
- Before-write covers Write, Edit and MultiEdit only: `claudecli/ClaudeEdits.java:18-28`.
- Auto-fix-only guards: `agent/AgentGuards.java:12-33`.
- Loop guard, Editora Agent only: `harness/Endurance.java:38-41`.
- Compaction: only a context-usage refresh, `claudecli/ClaudeCodeAgent.java:1618`.
- Windowless bridge without IDE state or debugger: `ui/WindowlessMcpBridge.java:157,172,357`.
- The Progress table in [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md#5-progress) is stale: G2, G4 and G6
  are on master.
