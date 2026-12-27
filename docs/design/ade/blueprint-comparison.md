# Blueprint against what was built (O1–O10)

Status: review of `exp/ade-objectives` at `8eefe9ff7`, 2026-12-18. Compares [BLUEPRINT.md](BLUEPRINT.md) and its
mockups with the branch, section by section and screen by screen. What was built is described in
[objectives.md](objectives.md); the plan and decisions D1–D10 are in [gap-analysis.md](gap-analysis.md). A dated review:
what it lists was then taken up in C1–C14 ([comparison-plan.md](comparison-plan.md)), and all of it merged to `master` on
2026-12-26 ([#2517](https://github.com/adriandeleon/Editora/pull/2517)), off by default.

**How the screens were taken.** The branch's build, `-Deditora.adeObjectives=true`, on Xvfb at 1280×990 (one at
1280×800), the fake agent, and a scratch store seeded with one objective that has everything at once: four criteria
(three checked by tests), a pending decision, a five-step plan with dependencies, two observed runs (one on the base),
two review groups, a recipe, two roles and a budget; plus three objectives in other states for Mission Control. The
seeded history ("Recent") is left over from the run the store was copied from. Screens are in
[assets/built/](assets/built/).

## Summary

- **The objective model is close to the blueprint; the screens are not.** All of §1, §4–§9 and §13–§15's domain
  exist in some form: the durable objective, criteria, autonomy apart from permissions, decisions that survive
  restart, a durable plan, evidence by revision, fail-before, semantic review metadata, recipes that only narrow,
  roles and budgets. The blueprint's screens are three-column, dark, full-page views (workspace, Mission Control
  columns, Decision Inbox, review, verification, timeline, context). The branch puts everything on **one card** over
  the transcript and reuses the existing panes. That was decided (D1 wrapper, D6 sorted list, O1 "no side pane"), but
  the card has grown to hold ten sections, and it no longer fits the window (bug 1).
- **Not built at all:** perspectives (IDE / ADE / Hybrid switcher, Take Over), the objective timeline, the Context
  Inspector, Conflict Radar, alternative implementations, metrics, and the DRAFT / PLANNING / PAUSING / VERIFYING /
  INTEGRATING states (they exist in the enum, nothing enters them).
- **Three problems found while comparing**, two of them bugs O10 introduced into O7/O8 (below).

## Problems found

### 1. The card overflows the window (bug)

> **Fixed in `73800b670`:** the decision now scrolls with the details, capped together
> ([fixed-card-open-decision-800.png](assets/built/fixed-card-open-decision-800.png)). Regression test:
> `AdeObjectiveDecisionsFxTest.anOpenCardWithADecisionWaitingFitsASmallWindowMenuBarAndToggleOnIt`.

With a decision pending and the card open, the middle column's minimum height is more than the window's. The
window's content is then laid out taller than the window and centred: the overflow is cut off at the top **and** the
bottom. At 1280×800 the menu bar, the session header and the card's own ▸ toggle are off the top, and the composer's
chips off the bottom, so the card cannot be closed with the mouse ([bug-card-overflow-800.png](assets/built/bug-card-overflow-800.png)).
At 1280×990 about 20 px of the menu bar is still cut. Cause, to be confirmed: the decision block sits outside the
details' scroll area, and the details' scroll area keeps a minimum height. Fix: the decision block inside the scrolled
part (or a max height on the whole card), and a test that opens a card with a decision at 1280×800 and checks the
menu bar's bounds.

### 2. "Newest run" became a role after O10 (bug)

> **Fixed in `73800b670`:** `ObjectiveAttention.leadRun` (the newest run that is no role) replaces `newestRun` at
> every call site below. In the app, Mission Control opened from the reviewer's session now shows the lead, and its
> row shows the branch. Regression tests: `ObjectiveAttentionTest`, `AdeObjectiveRolesFxTest`.

O7 and O8 use `ObjectiveAttention.newestRun(o)`, the last of `runIds`. O10 appends each role's run to `runIds`, so
once a role is added the newest run is the role, not the lead:

| Where | What goes wrong |
| --- | --- |
| Mission Control, jump palette, a *Done* notification (`AdeObjectives.open`) | Opens the role's session instead of the lead's. Seen: Mission Control opened *Reviewer: Fix the parser* ([bug-mission-control-opens-reviewer.png](assets/built/bug-mission-control-opens-reviewer.png)) |
| Mission Control row (`AdeSessions…branchOf`) | No branch: a side session's record has none ([mission-control.png](assets/built/mission-control.png), first row) |
| **Request Revision…** (`AdeObjectives.askRevision`) | The revision prompt goes to the newest role. A reviewer is held in Plan mode and cannot make the change; a tester is told to leave the production code to the lead |
| Review folder, open folder (`reviewFolder`, `openFolderOf`) | Harmless today: roles run in the lead's folder |

The O10 tests did not cover these paths. Fix: a `leadRun(o)` (the newest run that is not a role) for those calls,
and a regression test per row of the table that fails with the role last in `runIds`.

### 3. The workspace's Plan view contradicts its own count (UX)

The bar on the card says **Plan 2/5** (the objective's plan, O6). Clicking it opens the Plan pane, which shows each
turn's list for a live session, and for a session that is not open says *Open the session to see its plan and task
lists here.* ([workspace-plan-view.png](assets/built/workspace-plan-view.png)). The objective's plan stays on the
card. O7 listed this as left out; side by side it reads as broken. Either the Plan view shows the objective's plan, or
the bar drops the count.

## Section by section

Verdict: **Built** (as the blueprint asks), **Partly** (the core is there, parts are missing), **Differs** (built
another way, by a decision), **Not built**.

| § | Blueprint | Built | Verdict |
| --- | --- | --- | --- |
| 1 | Objective-centric; chat stays the steering surface; `--harness` mode | Objective as a wrapper over sessions (D1); the transcript and composer unchanged. No `--harness` flag (the ADE window is `--ade`) | Differs (D1) |
| 2 | Workspace: three resizable regions; Overview / Plan / Changes / Tests / Activity; current action, last progress; raw events in Activity; panel sizes and selection kept; inspector collapses | The window's own three columns (sidebar, transcript + card, side pane). The bar on the card opens the existing panes. Current action and progress are the transcript's. Expanded card and Mission Control filter not kept across restarts. See problem 3 | Partly |
| 3 | Mission Control: landing page, cross-project, filters (running, blocked, review-ready, completed, failed), cards with steps, branch, last activity, tests, changed files; dense list; search; sorting; deduplicated deep-link notifications | A sorted list (D6), not the landing page, no chord. Filters All / Needs you / Review / Running / Ended. Rows show steps, criteria, decisions, test runs, last change; **no changed files**; branch missing with roles (problem 2). Notifications deduplicated and deep-linked (O7) | Partly, differs (D6) |
| 4 | Composer: outcome, optional criteria, constraints, context, recipe, model, budget, isolation; agent proposes criteria; three autonomies separate from permissions; isolated worktree by default; never touch a dirty tree | Outcome, criteria, constraints, recipe chip, autonomy chip, the existing agent / model / mode / worktree chips. **No budget** in the composer (on the card after). No agent-proposed criteria. Plan only held by the plan lock in every path | Partly |
| 5 | Plan steps durable: dependencies, status, owner, evidence, revision, checkpoint; list or graph; insert, reorder, retry, cancel, reassign; scope changes surfaced; expected vs unexpected failures; never done on prose | Steps with stable ids, dependencies (from `objective_plan`), status, a criterion as check, revisions, scope change surfaced in amber, done only when its criterion is met. **No owner, no checkpoint per step, no graph, no developer edits** (insert, reorder, retry, cancel, reassign). Expected failure is fail-before's classification, not a step state | Partly |
| 6 | Decision Inbox: question, context, alternatives, trade-offs, recommendation, affected components, risk, blocking scope, expiry; approve / reject / own answer / defer; resumes only that scope; persisted; shared with agents; ADR export; separate from permissions; silence never approval | All of it except **affected components, blocking scope, expiry, ADR export**, and an inbox across objectives (decisions show on their card; Mission Control's Needs you filter lists the objectives) | Built, parts missing |
| 7 | Roles: coordinator, implementer, tester, reviewer; ownership; artifact exchange; per-role model; budgets; cancellation; inspection; parallel writers isolated; reviewer read-only | Tester and reviewer as side sessions, per-role model, reviewer held in Plan mode, reports reach the lead as notes, one shared budget, inspection via the role links. **No coordinator, no ownership, no separate worktrees for writers** (roles share the lead's folder) | Partly |
| 8 | Semantic review: group by intent / file / criterion / step / agent; hunks; rationale; accept, request revision, open in editor, references / diagnostics; acceptance is metadata; dependent hunks together; re-review on change; integration explicit | Groups by step and by criterion, of whole files; Accept as metadata with fingerprints; Request Revision (problem 2); re-review on change; files open in the Diff pane. **No intent / agent grouping, no hunks, no rationale per group, no LSP references or diagnostics** | Partly |
| 9 | Evidence: test, build, static analysis, diagnostics, manual review, artifact; command, exit, time, revision, output; fail-before for the right reason; existing tests pass; stale on change; claims never confused with observations | Observed test runs with command, exit, times, revision, counts; staleness by tree hash; reported checks never meet a criterion; fail-before classifies assertion vs other exception vs compile error vs pass. **Only test runs** (no build, diagnostics, static analysis, artifact kinds); output not kept; IDE-window runs not recorded | Partly |
| 10 | Timeline: record creation, plan approval, baseline, checkpoints, failures, integration; inspect, compare, fork, restore | The event log records most of these; the card shows the last eight. Checkpoints, fork and rewind exist per session (pre-existing). **No timeline view, no compare of two checkpoints, no restore from the objective** | Not built (parts pre-exist) |
| 11 | Context Inspector: usage, categories, pinned files, provenance, compaction; pin / exclude; secrets redacted | The existing context popover and usage ring (pre-existing, per session). The brief is re-sent after a compaction | Not built |
| 12 | IDE / ADE / Hybrid perspectives, switching without restart, Take Over / Resume, active worktree always shown | Two windows over one process (ADR 0023), pre-existing. No Hybrid, no Take Over | Not built (D8) |
| 13 | Recipes: version-controlled, stages, permitted tools, required artifacts, gates; schema, version, trust; never escalate | `.editora/workflows/*.json`, version 1, stages, checks, sign-off gates, trust + SHA-256 approval, unknown fields refused, autonomy only capped. **No permitted tools, no required artifacts, no enforced order**, no `agents/` or `policies/`, JSON not YAML (D5) | Partly |
| 14 | Agent Radar, Focus Mode, Steering Queue, Scope Guard, Conflict Radar, Agent Handoff, Objective Templates, Artifact Explorer, Explain This Change, Autonomy Budget, Session Replay, Command Palette | Autonomy Budget (O10, cost not tokens); Command Palette lists the open objectives and the commands Make, Edit, Accept, Cancel, Give Up, Mission Control and the five views (no pause, resume or review command); Scope Guard as plan scope change (not changed files); Objective Templates ≈ recipes; Agent Radar ≈ Mission Control. Steering Queue, Focus Mode, Session Replay pre-exist per session. **No Conflict Radar, Agent Handoff, Artifact Explorer, Explain This Change** | Partly |
| 15 | 13 states, transition validation, idempotent commands, restart reconciliation; domain objects; event store; JavaFX threading | All 13 states exist; **DRAFT, PLANNING, PAUSING, VERIFYING, INTEGRATING are never entered** (Make goes to READY; nothing verifies or integrates as a state). Transitions validated (Changed / Unchanged / Refused), idempotent by effect, restart reconciliation, writes off the FX thread on one chain, event log with sequence numbers. Domain: Objective, PlanStep, Decision, Evidence, WorkspaceRevision, ReviewGroup, Role, Budget exist; **no AgentRun, WorkspaceLease, Checkpoint, Artifact, PermissionPolicy** objects (sessions, worktrees and turn checkpoints stand in) | Built, partly |
| 16 | Phases with exit gates; feature flags; migration tests; metrics with baselines | See below. One system property, no setting (D2). Schema 1→8, each pinned and read back by older builds. **No metrics** (interruptions per objective, review time, …) | Partly |

### The blueprint's phase gates

| Phase | Gate | Status |
| --- | --- | --- |
| 1 Foundation | Create objective from existing chat; restart restores state; existing IDE behaviour unchanged | Met (Make Objective; restart tests; off by default, nothing loads). The *perspective switch* in its scope is not built |
| 2 Autonomy | Two isolated objectives run; blocked decision survives restart; pause / resume and cancel are safe | Decision survives restart: met (O3 test). Stop pauses, Cancel is refused while working: met. Two objectives at once: possible (one worktree each), but I found no test that runs two |
| 3 Verification | Real test output links to criteria and revision; stale evidence invalidates; review revisions work | Met for test runs (O4, O5, O8). Request Revision goes to the wrong run once a role exists (problem 2) |
| 4 Orchestration | Independent agent tasks coordinate safely; budgets and conflicts enforced | Budgets: met (O10). Coordination: tester and reviewer report to the lead. *Safely*: roles share one folder with no ownership. Conflicts: not built. Context inspector and alternative implementations in its scope: not built |

## Mockups against the build

The mockups are dark, three-column, full-page screens with a perspective switcher top right. The build keeps
Editora's light ADE window, its sidebar, and its side panes; the objective lives on a card over the transcript.
Neither theme nor layout was a requirement (blueprint §18), so the table below compares content, not look.

### Objective workspace ([mockup](assets/workspace.png) · [built](assets/built/card-open.png))

| Mockup | Built |
| --- | --- |
| Title + project / Overview · Plan · Changes · Tests · Activity | The card's header (◎ Objective, outcome, state pill, *n/m met*) and the bar *Overview · Plan 2/5 · Changes · Tests (2) · Activity* |
| Left column: objectives with state and *3/5 steps* | The sidebar lists sessions, not objectives; objectives are in Mission Control |
| Middle: plan steps with status (*Expected failure observed*) | Steps on the card ([card-criteria-plan.png](assets/built/card-criteria-plan.png)) with ✓ / ▸ / ○, *after s2 · done when c2 is met*; fail-before shows under the criterion, not the step |
| Right: implementer + branch, changed files, tests passed, context % | Roles as links; tests as evidence lines; **no changed-file count, no context %, no branch on the card** |
| *Steer agent… Autonomous · Pause* | The composer under the card; Stop. No Pause control |

### Mission Control ([mockup](assets/mission-control.png) · [built](assets/built/mission-control.png))

| Mockup | Built |
| --- | --- |
| Three columns: Attention inbox, Running, Completed | One list sorted the same way (D6), filter buttons with counts, Dense |
| *Upgrade dependencies · Architecture decision* | *Waiting for you · a decision waits for you · … Decisions waiting: 1* (doesn't say what kind of decision) |
| *3/5 steps · 4 files* | *Steps done: 2/5 · Criteria met: 4/4 · Test runs: 2*: **no file count** |
| *Merged into develop* / *Accepted* | *Completed* (how it ended isn't shown on the row) |
| Default landing page | Session ▸ Mission Control or Ctrl+K; the start screen stays the landing page |

### Objective composer ([mockup](assets/composer.png) · [built](assets/built/composer.png))

| Mockup | Built |
| --- | --- |
| Outcome & criteria as separate rows | One outcome field, criteria one per line, constraints |
| Autonomous · *Within approved permissions* | Autonomy chip (Plan only / Collaborative / Autonomous), apart from the Mode chip |
| *Test-first · Fail-before verification* | No switch; a recipe's test stage and *Check it fails before* on a criterion |
| *Isolated worktree · Enabled* | The existing *New worktree* chip |
| *Budget & model · Configure* | Model chip yes; **budget not in the composer** |
| *Create objective · Review proposed plan* | Enter starts it; with Collaborative the plan waits for approval in the transcript |

### Execution plan ([mockup](assets/plan.png))

A graph with a fork (integration tests and security review after implement). Built: a list with *after s3* lines;
the same dependencies, no graph. The blueprint allows a list as the default.

### Decision Inbox ([mockup](assets/decision.png) · [built](assets/built/card-closed-decision.png))

| Mockup | Built |
| --- | --- |
| Its own page: question and options left, details right | On the card, shown even when the card is closed: question, context, one button per option with trade-offs, *Recommended* tag, risk, own-answer field, Answer / Reject / Defer |
| *Affected components: Schema, repository, tests* | Not a field (the risk line carries it in this sample) |
| *Approve & resume · Record decision* | Choosing an option records it and sends it to the run that asked |
| *Defer / custom answer · Keep objective blocked* | Defer **unblocks** the objective (by design: a deferred decision stops holding it) |

### Agent orchestration ([mockup](assets/agents.png))

Developer → coordinator → implementer, tester, reviewer → shared objective. Built: developer → lead (the implementer)
plus tester and reviewer side sessions, sharing the objective through the brief, `objective_get` and notes to the
lead. No coordinator.

### Semantic review ([mockup](assets/review.png) · [built](assets/built/card-review-evidence.png))

| Mockup | Built |
| --- | --- |
| *Changes by intent*: Retry policy (criteria 1–3, 2 files), Regression coverage, Build configuration | *By step* / *By criterion*: *s2 Create regression tests · Files: 1*, *s3 Implement the retry policy · Files: 3* |
| Header *4 files · +142 / −18 · 28 tests passed* | Heading counts groups to review, accepted, revision asked; **no line counts, no test summary** |
| Right: the file's hunks with rationale | File links open the Diff pane; **no hunks or rationale on the card** |
| *Open in editor · Inspect references* | Not on the card (the Diff pane and IDE window have them) |
| *Request revision · Or accept review group* | Accept and Request Revision… per group (problem 2) |

### Acceptance & verification ([mockup](assets/verification.png) · [built](assets/built/card-criteria-plan.png))

| Mockup | Built |
| --- | --- |
| *4/4 criteria satisfied · human review pending* | *4/4 met* on the card's header |
| Criterion → named test method (*shouldLimitRetries*) | Criterion → test class (*By RetryPolicyTest*), every test, or by you; no methods |
| *Before implementation · 4 expected failures* | Per criterion: *Fails before, on an assertion (AssertionFailedError): it shows the change · base f6568eb* |
| *After implementation · 28 tests passed* | *Met · its tests passed at files dd909a0*; evidence line *Maven test: passed 28, failed 0 · observed at files dd909a0* |
| *Build & diagnostics · no new issues* | Not built (test runs only) |
| *Review · Pending human approval* | Accept on the card (disabled while a decision waits) |

### Timeline ([mockup](assets/timeline.png)), Context Inspector ([mockup](assets/context.png)), Perspectives ([mockup](assets/perspectives.png))

Not built. The card's *Recent* shows the last eight events, without checkpoints, compare, fork or restore. Context
usage is the existing per-session popover. Perspectives stay the two windows.

### Lifecycle ([diagram](assets/lifecycle.png)) and architecture ([diagram](assets/architecture.png))

The lifecycle diagram's main path runs Draft → Planning → Ready → Running → Verifying → Review ready → Integrating →
Completed. The build runs Ready → Running ⇄ Waiting for decision / Paused → Review ready → Completed (or Failed,
Cancelled). Planning is the agent's plan mode, not a state. Verifying is the evidence on each criterion. Integrating
is left to the developer's commit or PR. The architecture diagram's layers map one to one: perspectives = the ADE
window; application service = `AdeObjectives`; durable state = `ObjectiveStore`; execution coordinator = the
lifecycle hooks and the reconciler; the four adapters = the agent runtime, plan lock + budget, worktrees + `WorkspaceRevision`, and
`AdeEvidenceRecorder`.

## What I'd do with this

1. **Fix problems 1 and 2 on the branch**, with regression tests, before any review of the whole experiment: both
   are visible in normal use, and problem 2 sends work to an agent that can't do it. *Done in `73800b670`.*
2. **Decide the shape before building more.** The card now holds the decision, overview, budget, recipe, roles,
   criteria, plan, review, evidence, actions and history. The blueprint's answer is a page per concern (workspace
   tabs). The branch's bar already names those tabs; making Plan, Changes (review groups) and Tests (criteria +
   evidence) show the objective's own content in the side pane would match the mockups more closely, without the
   side pane that O1 avoided (problem 3 is the first case).
3. Then, by the blueprint's own priority (reliable single agent first): build and diagnostics evidence, step owners
   and per-step checkpoints, the timeline view, a changed-files count. Perspectives, Take Over, Context Inspector,
   Conflict Radar and alternatives stay after the ADE dogfood verdict (D8).
