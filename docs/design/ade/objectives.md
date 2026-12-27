# Objectives in the ADE: as built (O1–O10, C1–C14)

Status: **on `master` since 2026-12-26 ([#2517](https://github.com/adriandeleon/Editora/pull/2517)), still an experiment and
off by default** (see [Switch](#switch)). O1–O10 were built 2026-12-16 to 2026-12-18, C1–C14 2026-12-18 to 2026-12-20.
When it merged it had run only with the test suite's fake agent. Whether it gets a setting, or goes, is still open.

Plan and reasoning: [gap-analysis.md](gap-analysis.md) (sections 7 and 8) for O1–O10,
[comparison-plan.md](comparison-plan.md) for C1–C14. Where they differ, this page says what was built and why. "The
branch" on these pages is `exp/ade-objectives`, where it was built.

An **objective** is an outcome to reach, the criteria that say it is reached, and a state that outlives the app. It
wraps one or more ADE sessions (its *runs*); a session with no objective behaves exactly as before.

## Switch

Off unless the JVM starts with `-Deditora.adeObjectives=true` (`ObjectiveStores.SWITCH`). Off, the window registers
no objective command, adds no menu row, shows no card and never reads or writes `objectives/`. There is no setting,
so no settings migration (decision D2).

## What the developer sees

- **Session ▸ Make Objective…** on the shown session opens a dialog: the outcome (pre-filled from the session's
  title) and the criteria, one per line. Blank lines are dropped. A session has at most one open objective.
- A **card** over the transcript: ◎ Objective, the outcome, a state pill in words (*Ready*, *Running*, *Waiting for
  you*, *Paused · interrupted by a restart*, *Ready for review*, *Completed · accepted with criteria unmet*, …), and
  *n/m met*. ▸ opens it: the criteria as check boxes, Accept / Edit… / Cancel Objective / Give Up, and the latest
  eight events. Under a live session's header it sits in the header box; over a closed session's read-only view it
  is the side's top alone, since that view draws its own header.
- **Session ▸ Edit / Accept / Cancel / Give Up Objective** act on the shown session's open objective.
- The next prompt carries the **brief** (outcome, constraints, criteria with their marks, and "do not claim a check
  you did not run"), sent before the prompt and not shown in it. A line under the prompt says *Objective sent to the
  agent*. It goes once after Make, again after Edit, and again after the agent compacts its context.
- **Accept** with every criterion met completes it. With some unmet it asks first (Cancel is the default); a yes
  completes it with the reason *accepted with criteria unmet*, kept in the history (decision D9).

## States and what moves them

All thirteen blueprint states exist (`ObjectiveState`); O1 drives READY, RUNNING, WAITING_FOR_DECISION, PAUSED,
REVIEW_READY and the three ended states. Ended states (COMPLETED, FAILED, CANCELLED) come only from the developer.

| What happens | Objective goes to |
| --- | --- |
| Make Objective | READY |
| A prompt is sent in a run | RUNNING (said at send time, see below) |
| The run asks (NEEDS_YOU) | WAITING_FOR_DECISION · *the agent asks* |
| The run's turn fails | WAITING_FOR_DECISION · *the run failed* |
| The run's turn ends | REVIEW_READY |
| Stop while it runs | PAUSED · *stopped* |
| First look after a launch, nothing running | PAUSED · *interrupted by a restart* |
| Accept / Cancel / Give Up | COMPLETED / CANCELLED / FAILED; refused while the agent works or asks |

A run's DONE or FAILED from **before** the objective existed does not move a READY objective: that turn did not
work on it. Several runs are taken together by rank: asks > works > failed > done > idle.

## How it is built

```
ui/AdeObjectives (one per ADE window)            com.editora.objective (pure, @NullMarked)
  listed() ← AdeSessions' catalog listing   ──►    ObjectiveReconciler: run statuses → command
  heard()  ← transcript events (compaction)        ObjectiveTransitions: state × command → Changed | Unchanged | Refused
  prompting() ← AdeChatLifecycle's send path        ObjectiveBrief: objective → Markdown
  commands, dialog, confirm                         ObjectiveStore: objectives/index.json + <id>.events.jsonl
ui/AdeObjectiveCard (one per side)                  ObjectiveStores: per-config store, ordered write chain
```

- **No session schema change.** `Objective.runIds` holds session ids (D3). Deleting `objectives/` returns the app to
  how it was.
- **Idempotent by effect, not by command id.** A command whose effect already holds returns `Unchanged` and writes
  nothing. The reconciler therefore sends its command on every catalog listing and the store, which holds the newest
  copy, decides. The window never filters against its own copy, which may be a step behind.
- **Prompt time is said, not inferred.** A turn quicker than the catalog listing would never show WORKING, so
  `prompting()` says RunWorking as the prompt goes. Until the catalog writes the run's record anew, the record from
  before the prompt counts as working: else the previous turn's DONE, still listed as the prompt goes, bounced the
  objective to Ready for review and back (seen in the app; `AdeObjectivesFxTest` now counts one Running and one
  Ready for review per turn).
- **Store.** Index written whole and atomically; events appended, numbered per objective, owner-only on POSIX; a torn
  last line is skipped; a corrupt index is moved aside; an index from a newer build is copied to `index.json.v<n>.bak`
  before it is rewritten; an unknown state reads as PAUSED. The index shape is pinned in `StoreShapeGuardTest`.
- **Event log holds no free text.** Details are ids, criterion marks (`c1=MET`), revision numbers and reason keys.
  The outcome and criteria live only in the index.
- **Threading.** Writes run on the chain (`objective-store`), never on the FX thread; observers hand back with
  `Platform.runLater`. Writes are awaited at quit (2 s).
- **Restart.** The first look once both the store and the catalog are read pauses a busy objective whose runs are
  not working or asking. A brief made or revised but never sent (no BRIEF_SENT after the last CREATED/REVISED) is due
  again. The first look is per window: a second ADE window's first look only pauses objectives that are stale anyway.

## O2: the composer and autonomy

**The composer.** With the switch on, the start screen's card has an **Objective** chip. On, the prompt asks *What
outcome do you want?*; under it go the acceptance criteria (one per line; Enter adds a line, Ctrl+Enter starts) and
the constraints (Enter starts); an **autonomy** chip joins the bar. Enter starts the session as before (project,
worktree, agent, model, mode: the same start path), with the objective made before its first prompt: the outcome is
that prompt, and the brief goes with it. More options… hides while the chip is on, since the New session dialog has
no objective of its own; `AdeNewSessionDialog.Request` carries the objective (`Request.objective`), so a later dialog
row needs no new plumbing. The Make and Edit dialogs gained Constraints and Autonomy too.

**Autonomy and the mode are kept apart.** The Mode chip is the permission mode the developer picked, recorded on the
session as before. Autonomy says how the objective runs:

| Autonomy | Starts in | Plan | Held |
| --- | --- | --- | --- |
| Plan only | the agent's plan mode, whatever mode was picked | its reply; nothing to implement | in plan mode, always |
| Collaborative (default) | the agent's plan mode | waits for approval; Implement switches to the mode picked | no |
| Autonomous | the mode picked | as the agent does it | no |

The brief says the autonomy in words, so the agent knows too.

**Plan only never leaves plan mode.** The session asks the objective (`AgentSession.planLock`, a snapshot readable
from any thread) at each point a mode can change:

- the agent starts: put in its plan mode whatever start mode was kept (`startMode`);
- the mode picker, Implement or any other `setMode` to a mode that is no plan mode: refused, the status line says why;
- the agent switches by itself (`current_mode_update`): put back (`holdPlan`), and a line says so;
- the agent asks to leave ("Ready to code?", a `switch_mode` permission request): answered *keep planning* at once,
  before any kept rule could allow it; its plan shows as a written plan, and a line says it was kept planning;
- an objective that becomes plan only (Make or Edit) puts its live session back in plan mode.

A plan-only turn leaves no waiting plan (nothing to implement), so the composer stays a composer and the decision dock
does not take the next prompt as a rejection reason. Plan only is offered only for an agent with a plan mode: the
composer disables it for an agent whose known modes have none (unknown modes, as before its first run: offered), and
Make or Edit refuse it for a live agent without one, since nothing would hold that agent to planning.

**What O2 left out.** The optional first turn that proposes criteria for confirmation: free text from the agent is a
poor source of criteria, and O3's MCP tools give a structured way (an agent proposing criteria through a tool). The
after-plan mode is not kept across a relaunch: a collaborative session reopened later implements in the mode
Implement would choose by itself.

## O3: decisions

An objective's agent can put a **decision** to the developer, and read its objective, through two MCP tools of its
chat (`McpChats.OBJECTIVE_TOOLS`), offered only by a window with objectives switched on and reached with the chat's
token like the side-session tools:

| Tool | Does |
| --- | --- |
| `objective_get` | The chat's open objective: outcome, constraints, criteria with the developer's marks, autonomy, state, revision, and the decisions with their answers. Read-only. Texts through the window's redaction, as the brief |
| `request_decision` | `question` (required), `context`, `options` (at most 6; each `{label, tradeoffs}` or a bare label), `recommended` (an option's label) and `risk`. Returns **at once** with the decision's id and tells the agent to end its turn: the answer comes as its next prompt |

**What a decision does.**

- It is stored on the objective, in the index, before the agent hears its id, so the id survives a restart. The event
  log gets `DECISION_ASKED d1` and `DECISION_ANSWERED d1=CHOSEN`, never the question or the answer (the rule of O1:
  no free text in the log).
- A **pending** decision holds the objective in *Waiting for you · a decision waits for you*. Asked during a turn,
  that turn's end holds it instead of Ready for review; asked between turns, it waits at once. Accept is refused
  while it waits (Cancel and Give Up are not: the developer may still drop the objective).
- **Silence is never approval.** No time, restart, stop or later turn answers it. It is not *busy* (no live agent
  holds it), so the first look after a launch leaves it waiting rather than pausing it as interrupted.
- The same question from the same run while it is open is the same decision (idempotent by effect, as in O1). At most
  three wait at once; a fourth is refused with words telling the agent to end its turn.
- **Permission requests stay separate.** A tool permission, a question (AskUserQuestion) and a plan approval still go
  on their own cards in the transcript and are answered there; `request_decision` neither creates nor answers one.
  This holds by construction (separate channels), not by a test.

**The developer's side.** The objective card shows each open decision under its line, whether the card is open or
not: the question, the context, one button per option with its trade-offs (the recommended one in the accent colour
and tagged *Recommended* in words), the risk, a field for the developer's own words, and **Answer**, **Reject** (the
field's words go as the reason) and **Defer**. A line in the run's transcript says a decision was asked.

| Answer | Recorded as | The run is told |
| --- | --- | --- |
| An option | `CHOSEN`, its label | the option chosen; go on accordingly |
| Their own words | `ANSWERED`, the words | the words |
| Reject | `REJECTED`, the reason (may be empty) | take none; propose another way or ask again |
| Defer | `DEFERRED` | do not act on anything that depends on it; go on or end the turn |

The answer is recorded first, then sent as a prompt to **the run that asked**, and to no other (`Decision.runId`):
queued after a running turn, or, for a chat that is closed (after a restart), the chat is resumed and the prompt goes
once it is (`AdeChatLifecycle.openThenSend`). The prompt shows in the transcript as sent, so the developer sees what
the agent was told. If it cannot be sent (the chat archived), the echo area says the answer is recorded and asks the
developer to tell the agent. A deferred decision stops holding the objective, stays on the open card without Defer,
and can be answered later the same way.

**The brief** of a plan-only or collaborative objective now says to use `request_decision` for a major decision, if
the agent has it, and to end the turn and wait. An autonomous objective's brief does not.

**What O3 left out.**

- **The Editora Agent** (in-process): its tool parameters are strings, numbers and booleans, and `options` is an array
  of objects. Its tools stay the MCP chat tools minus the objective tools (`EditoraAgentSessionToolsTest.AGENT_TOOLS`).
- **ADR export** (optional in the plan): came with [C6](#c6-decisions).
- **Agent-proposed criteria** (left from O2): a tool like `propose_criteria`, with Accept on the card, would fit the
  same shape. Not built.
- **Expiry** (in the blueprint's structured request): came with [C6](#c6-decisions); it pauses and says so, and
  approves nothing.
- Re-asking a **deferred** decision returns its id and does not make it pending again.
- No notification or sidebar mark for a pending decision: the card and the state pill say it; the session row shows
  the session's own status.

**Compatibility.** The index shape changed (`decisions` on each objective): `ObjectiveStore.SCHEMA_VERSION` is 2 and
the shape is pinned again in `StoreShapeGuardTest`. An O1 or O2 build reading it copies it to `index.json.v2.bak`
first, then writes it without the decisions.

## O4: evidence

A criterion can now be **checked by tests**: Editora marks it from the test runs it observes, and nobody's word marks
it, the developer's or the agent's. A criterion is still checked **by hand** unless the developer says otherwise.

**Who checks a criterion.** Each criterion on the open card has a menu: *Checked by you* (the box, as before),
*Checked by every test of the folder*, or *Checked by a test class…* (a field takes a name such as `ParserTest`; a
simple name matches the qualified one). Changing it unchecks the criterion and lets the evidence already recorded
decide it at once (`ObjectiveCommand.SetCheck`, event `CHECK c1=TEST`). The box of a criterion checked by tests is
replaced by its status in words, coloured for what it means:

| Status | Says | When |
| --- | --- | --- |
| Met (green) | Met · its tests passed at files `3fa2c1d` | the newest observed run of what it names passed |
| Not met (red) | Not met · failed tests: 2 | that run failed |
| Stale (amber) | Stale · the files changed since its run, or while it ran, or could not be read | the run says nothing of the files now |
| Not checked yet | Not checked yet · no observed run of it | no observed run ran what it names (a run of one class does not cover *every test*) |

The developer can still accept with such a criterion unmet, recorded as an override (D9), as before.

**Evidence** (`objective.Evidence`) is one check, with who saw it:

- **Observed**: a run of the folder's windowless test runs (`TestRunTracker`: the Run pane's *Run Tests*, the Editora
  Agent's `run_tests`), watched by `AdeEvidenceRecorder`. It holds a lease on the services of each folder an open
  objective works in (a lease builds nothing until a part is used) and hears each run: at its start it reads the
  folder's files, at its end it reads them again and records the run with its tool and task, whether every test of the
  folder ran, the counts, the test classes with theirs (at most 300), the exit code, the times, the files it started
  at, and whether they moved while it ran. A run that started before the folder was followed is not recorded: its
  start was not seen.
- **Reported**: the last check the agent ran in its own shell during a turn (`mvn test`, `npm test`, …), as its tool
  calls tell it (`TurnEvidence.lastCheck`). Kept and shown, in italics, as *reported by the agent, not observed*; it
  never meets a criterion, however it went. `run_tests` and `test_results` are not reported: they read the observed
  runs.

**Files** (`objective.WorkspaceRevision`) are the commit checked out and the Git tree hash of the folder's files as
they are on disk, edits not committed included, ignored files not. `AdeWorkspaceRevisions` writes the tree through an
index of its own (`editora-evidence.index` in the repository's Git folder, started from a copy of the repository's
index), as the turn checkpoints do: the repository's index, branch and working tree are never touched. A folder below
the repository's top has the tree of that folder, so a change elsewhere leaves its evidence as it was.

**Stale.** Observed evidence goes stale when its folder's files are read again and differ (`ObjectiveCommand.
FilesRead`, event `EVIDENCE_STALE e1`). They are read when a new run starts there (older runs at other files go stale
at once), when a turn of the objective's run ends, when the developer opens the card's details, and **before
Accept**: Accept reads them first, so a test criterion met at files edited since is stale by the time it is weighed,
and Accept asks for the override. An edit by hand while the card stays shut is seen at the next of these.

**Stored.** The index keeps the evidence (the newest 20 per objective; ids never reused) and each criterion's kind and
test class; the event log keeps only ids (`EVIDENCE e1=OBSERVED`), never names or output. A criterion checked by tests
is read back with the status its kept evidence gives, never a stored one alone; an unreadable run is dropped, not its
objective.

**The agent** learns it two ways. The brief names each test criterion and what must pass, says when the last run is
stale, and says that only a run Editora observes meets it, that tests run in its own shell count as reported, and
that any edit after a run makes it stale. `objective_get` gives each criterion's `checkedBy` (`developer`, `tests`, or
`tests: ParserTest`).

**What O4 left out.**

- **Builds and diagnostics**, and **test runs in an IDE window**: built in [C4](#c4-evidence-beyond-tests). `COVERAGE`
  and `REVIEW` are still refused (`kindNotYet`).
- **A `run_tests` tool for outside agents** (Claude Code and the others): they run tests in their own shell, which is
  reported, not observed. Offering the Editora Agent's `run_tests` through the chat token would make their runs
  observed; it is new agent access, so it waits for adl's say.
- **Method-level checks** (`ParserTest#parses`): built in C4.
- **Watching the files**: they are read at the moments above, not on every save.

**Compatibility.** The index shape changed (`evidence` on each objective, `check` on a criterion):
`ObjectiveStore.SCHEMA_VERSION` is 3 and the shape is pinned again. An O3 build reading it copies it to
`index.json.v3.bak` first, then writes it without the evidence; a criterion's kind it keeps, and reads a test
criterion's stored status as it is.

## O5: fail-before

A regression test should fail on the code before the change, and for the right reason (AGENTS.md). O5 runs a
criterion's test class on its objective's **base** and records what it showed, and why.

**The base** is the files before the objective's first turn: the start checkpoint (H4) of the turn whose prompt
carried its first brief. The prompt waits for that checkpoint, so it holds the files as the agent found them,
uncommitted edits included, ignored files not. The tree is kept under `refs/editora/objectives/<id>/base` in the
repository, so Git never collects it, and stored on the objective (`ObjectiveCommand.SetBase`, event `BASE`). It is
taken once: a later turn, a revision or a restart never moves it. An objective made before O5 takes its base from its
next turn. A chat with no checkpoints (an IDE window's agent, a folder outside Git) gives none.

**The run.** A criterion checked by a test class gets **Check it fails before** in its menu, once a base is kept. It
runs on a virtual thread (`AdeFailBefore`):

1. A scratch worktree of the folder's repository, detached at HEAD, under the system's temp folder.
2. Its files made the base's (`git read-tree -u --reset <base>`, as Fork from here does).
3. The test class's own source copied in as it is now, found in a test source folder of the objective's folder by
   its name (`ParserTest`, or `demo.ParserTest` where two share a name). **Every other file stays as the base had
   it**, other tests too, so a test the change edited elsewhere cannot stop the compile (the CI check has to leave
   such files out by rounds).
4. Maven or Gradle runs that one class (`-Dtest=ParserTest`, `--tests`), at most 15 minutes.
5. The worktree is removed, whatever happened. The folder's own files, index, branch and stash are never touched.

**What it showed** (`objective.FailBefore.classify`), from the reports and the last 400 lines of output:

| Result | When | Card says |
| --- | --- | --- |
| Fails on an assertion | a test failed with a `<failure>` (AssertionError and its kin) | Fails before, on an assertion (AssertionFailedError): it shows the change |
| Fails, not on an assertion | tests failed only with `<error>`: another exception | Fails before, but on NullPointerException, not on an assertion: make sure it fails for the right reason (amber) |
| Does not compile | no test ran, and the compiler stopped on the test's own file | Does not compile against the code before, so it cannot tell (amber) |
| Passes | its tests ran and passed, and the build succeeded | Passes on the code before: it does not show the change (amber) |
| Not run | the build failed elsewhere (the old code itself, a dependency), or nothing ran | Did not run on the code before (the build failed): nothing is known (amber) |

The reason kept is an exception type or a file name, never a message. The result is **evidence**
(`Evidence.failBefore`, event `FAIL_BEFORE e3=FAILS_ASSERTION`), shown under the criterion's status and in the
evidence list. It never decides a criterion: it ran other code (`Evidence.testRun()` is false, and `EvidenceRules`
reads only test runs). It goes stale like any observed evidence when the folder's files change.

**Compatibility.** The index changed (`base` on an objective, `failBefore` on evidence): `SCHEMA_VERSION` is 4,
pinned again. A run on the base is written with source `BASE`, which no O4 build knows: an O4 build reads it as
reported, so it never takes a pass on the old code for a pass of the files now.

**What O5 left out.**

- **The agent is not told.** Neither the brief nor `objective_get` says what the run on the base showed; an
  `objective_fail_before` tool, or a line in the brief, would let an agent see its test does not fail for the right
  reason.
- **No criterion requires it.** A criterion "fails before, then passes" (met only by both) is one step further; for
  now the developer reads the line.
- **Go, Cargo, npm and the others**: one test class runs only with Maven and Gradle, as in the Run pane.
- **Feeding CI**: `scripts/ci/FailBefore.java` still counts any failure. The classifier is pure and could be shared.
- **Choosing the base**: always the first turn's start; a base picked from History is not offered.
- The base ref stays in the repository after the objective ends (a few bytes; `git update-ref -d` removes it).

## O6: durable plan

An agent's plan list (ACP `plan` updates: Claude Code's to-do list, Codex's plan) is sent whole each time, with no
ids, and used to live only in the transcript, one per turn. O6 keeps it on the objective as **steps with ids that
last**.

**Steps.** `objective.PlanStep`: an id (`s1`, `s2`, …, given once, never reused), the text, the status its agent gives
(pending, in progress, done), a priority, the steps it waits for, the criterion that checks it, and whether the plan
dropped it. A dropped step is kept, so its id is never given to another and history can name it; past 60 steps the
oldest dropped go.

**Matching** (`objective.PlanMatcher`, pure). Each update is matched to the steps the plan has:

1. an id the step says it has (only `objective_plan` gives one);
2. the same text, case, spacing and a closing full stop aside;
3. much the same text: character pairs in common (Sørensen–Dice) of at least 0.7, or 0.55 at the same place in the
   list. *Add a retry to the payment client* → *Add retries to the payment client* keeps its id (0.88); *Fix the
   parser* → *Fix the lexer* (0.64) does only at the same place; *Read the code* → *Fix the parser* (0.32) never.

Anything else is a new step. A step dropped and sent again comes back with its id.

**Revisions.** A step added, dropped or reworded, or the plan first set or set by the tool, is a revision: event
`PLAN r3 +2 -1 ~0`. A status alone is not: event `STEP s2=DONE`. Step texts stay in the index, out of the log. A
revision **changes the scope** when a step not done is dropped, or the steps not done grow by more than half and by
at least two. A new list once every step is done is the next part of the work, not a change of scope. A change of
scope is said in the window, opens the card, and shows in amber under the plan's heading (event `… scope`).

**The tool.** `objective_plan` (MCP, a chat of a window with objectives on, like `request_decision`) sets the plan
whole: each step's id (from `objective_get` or the last call; left out for a new step), text, status, priority, the
1-based places of the steps it waits for, and the criterion that checks it. It is checked whole and refused with what
to fix: no steps, more than 30, a blank step, a criterion the objective does not have, a dependency on itself or on no
step, or dependencies that go round in a circle. Once the tool set the plan, the agent's list no longer changes it.
`objective_get` returns the plan, and each step's `done`: `yes`, `no`, or `claimed`.

**Done needs evidence when a step names a check.** A step that names a criterion is done only when that criterion is
met (`Plan.verified`); its agent's word alone shows as *done by its agent's word, but c1 is not met* in amber, and
the heading's count ("2 of 5 done", never a percentage) leaves it out. A criterion revised away is dropped from the
steps that named it.

**The brief** lists the plan with its ids when there is one (so it comes back after a compaction) and says, hedged,
that Editora keeps the plan list and that `objective_plan` exists.

**Compatibility.** The index has a `plan` on each objective: `SCHEMA_VERSION` is 5, pinned again. An O5 build reads
the index and ignores the plan; if it writes the index, the plan is gone and the agent's next list makes it again. A
plan that cannot be read is dropped and its objective kept.

**What O6 left out.**

- **Owners.** Built in [C5](#c5-plan-control).
- **Turns to steps.** Which turn worked on which step (for O8's review groups) can be read from the `STEP` events'
  times, not recorded as such.
- **The Plan pane** still shows each turn's list as sent, under the objective's plan (C1 moved the plan there from
  the card).
- **Markdown plans** (Plan mode's written plan, `PlanText`) are not read into steps.
- **A step's own evidence.** A step is checked only through a criterion; a step that names a test of its own is O8's
  or later.

## O7: Mission Control and the objective workspace

**Mission Control** (`ui.AdeMissionControl`; Session ▸ Mission Control, or Ctrl+K and its name) covers the focused
side's middle column as the start screen does, and Esc or *Back* puts back what it covered. It lists every objective
of every project the store holds, in one list (D6: a sorted list, not columns), sorted by what needs the developer
first (`objective.ObjectiveAttention`, pure):

1. **Needs you**: a decision waits, or it was paused (the app quit while it worked);
2. **Review**: its run is done and it waits to be accepted;
3. **Running**: it works, or is about to;
4. **Ended**: completed, failed or cancelled;

and within each, the latest changed first. Its heading counts each group. Each row says the outcome, then its state,
project, its run's branch, the plan's steps done (O6), the criteria met, the decisions waiting, the test runs observed
(O4) and when it last changed: what it can show, each only when it has one, and **never a percentage**. A row's mark
(●, ◉, ◎, ○) goes with the words, amber for Needs you.

**From the keyboard.** The search has the keyboard when it shows; it matches every word typed in the outcome, the
criteria, the id, the project or the branch. ↓ goes into the list, Enter opens the objective (from the search, the first
one listed), Ctrl+F goes back to the search, Esc goes back. The filter buttons (All, Needs you, Review, Running,
Ended, each with its count) and *Dense* (one line a row) are on the Tab order. Mission Control has no chord of its
own: a default one would go in all nine keymaps, for an experiment behind a switch (left to adl).

**Opening an objective** shows its lead's session (its newest run that is no role, O10) as its sidebar row does (the session Mission Control covered
comes back as it was when it is that one), opens its card and puts the keyboard on it. A run this window does not list
is said in the status line.

**The jump palette** (Ctrl+K) lists the open objectives before the sessions, by the same order, each saying
*Objective · state · project*; choosing one opens it. They are session rows (`#` narrows to them too): an objective
wraps its sessions (D1), and a new row kind would have touched the palette's ranking for little.

**The workspace** (`ui.AdeObjectiveWorkspace`) is a bar on the card, opened: *Overview · Plan · Changes · Tests ·
Activity*, the roadmap's names for panes the ADE has: Overview is the card with the side pane closed; Plan is the Plan
pane; Changes, the Diff pane; Tests, the Run pane; Activity, the History pane, each for the objective's run, the
session the card is on. Since C1 each of those panes shows the objective's own part at its top (below). Plan counts the plan's steps done (*Plan 3/5*) and Tests the runs observed (*Tests (2)*). The
commands `ade.objective.view.*` choose one from the keyboard (Ctrl+K). The blueprint's three regions are the window's
own: the sidebar (and Mission Control) to navigate, the middle column with the card to follow the work, the side pane
to supervise.

**Notifications link to the decision or the review.** A change of the store that makes a decision wait, or makes an
objective ready for review, posts one desktop notification (`ObjectiveAttention.notices`): a decision as *Needs you*
says in Settings, ready for review as *Done* says, and neither while the developer looks at the run. Each is posted
once (keyed by the objective and the decision, or by the change that made it ready), by the one window whose agent
runs the objective (another ADE window lists it, but does not tell it), and never for what an objective already
waited on when the window first read the store (after a restart). A click brings the window forward on the run, the
card open, the keyboard on the decision's recommended option (else its first, else its own answer), or on Accept. A
turn of a chat working on an open objective no longer posts its own *finished* notification: its objective's says
what the end of the turn means. Permission requests, failures and *looks stuck* still post their own (O3: permissions
stay apart).

**What O7 left out.**

- **A chord for Mission Control**, and Mission Control as the ADE's landing page (the blueprint's): the start screen
  stays the landing page; both are adl's call.
- **Changed files** on a row: no objective records its files; the Diff pane counts them for its run.
- **Panel sizes and the selection across restarts** for Mission Control: the dense switch and the filter last as long
  as the window. The side pane per session is already remembered (P7).
- **Pause and Steer** in the workspace: the composer and Stop are there, under the card.
- **A Plan view of the objective's own plan**: Plan shows the Plan pane, which lists each turn's list (O6 left it so);
  the objective's plan is on the card.

## O8: semantic review

**What is reviewed.** When a turn of an objective's run ends, the files it changed are kept with the objective
(`objective.TurnRecord`), named under the run's folder: those its start and end checkpoints differ by (H4, whatever
wrote them: the agent's edits, its shell, a codemod), and those its agent wrote through Editora (the change sets, for a
folder that is not in Git). With them go the plan steps the turn worked on (`ReviewGroup.stepsWorked`): those in
progress as it began or as it ended, and those whose status it changed. This is the roadmap's *turn → step mapping*,
recorded, not read back from the `STEP` events' times. A turn that changed no file is not kept; at most 100 turns and
200 files a turn are.

**Groups** (`objective.ReviewGroup`, pure) are made of whole files, every file of every turn in them:

- **By step**, the default: one group for each plan step a turn worked on, then *Not in any step* for the turns that
  worked on none (no plan yet, or a turn between steps). A turn that worked on two steps is in both, whole.
- **By criterion**: one group for each criterion, gathering the steps that check it (a step's check, set with
  `objective_plan`, O6), then *Not checked by a criterion* for the files no such step changed. An agent's plan list
  names no check, so its objective's changes are all in that last group until the agent uses the tool.

A file is never split between groups: a change and what depends on it in the same turn move together (the roadmap's
*dependent hunks move together*); a group never holds part of a file. Its changes are shown hunk by hunk since C7.

**Review** (`ui.AdeObjectiveReview`) is a section of the card, opened, below the plan (since C1: of the Diff pane's
objective part), once a turn changed a file: a
heading counting the groups to review, accepted and with a revision asked; *By step* and *By criterion*; and a row a
group: where it stands, its step's or criterion's id and words, its files (each a link that opens its change in the
Diff pane: the Branch scope when the run has one, else the folder against its last commit, where a file the agent's
shell wrote shows too), and **Accept** and **Request Revision…**.

- **Accept** records, with the objective (`GroupReview`, `MarkGroup`), that the developer accepted the group, with each
  of its files' fingerprint now (`AdeReviewed.fingerprint`, as Mark as Reviewed takes it). It is **review metadata
  only**: no file, hunk, index or status is touched, and the objective's state does not move; accepting the objective
  is still Accept on the card.
- **Request Revision…** opens a field for what should change; Enter sends it (Esc closes it). The note is recorded with
  the fingerprints, then sent to the objective's lead (never a role) as its next prompt, naming the step or criterion and the
  group's files. The objective works again as for any prompt.
- **Re-review**: a group's files are fingerprinted again when the card shows a change of its review, plan or criteria,
  and when it is opened. A group accepted whose files changed since, or that a new file joined, says *Changed since
  accepted*; one whose revision was asked says *Revised: review again* once its files changed, in amber both.
  Accepting it again takes the fingerprints anew.

The log holds `TURN <run>#<turn>=<files>` and `REVIEW <key>=accepted|revision`: no file name and no note. The index
holds the turns and the marks (`review`), schema 6.

**Compatibility.** `SCHEMA_VERSION` is 6, pinned again. An O7 build reads the index and ignores the review; if it
writes the index, the review is gone and the next turn starts it again. A turn or a mark that cannot be read is dropped
alone, the objective kept.

**What O8 left out.**

- **Hunks**, **grouping by intent or by agent**, **references and diagnostics**: came with [C7](#c7-review-hunk-by-hunk).
- **Accept with groups not reviewed**: Accept on the card does not ask; a group's review stays its own.
- **Turns before O8**, and turns of a run in another folder than the lead's: their files are named under the
  folder they ran in and read under the lead's.

## O9: workflow recipes

**A recipe** is a project's `.editora/workflows/<name>.json` (JSON, as the rest of `.editora/`: decision D5), version
1:

```json
{
  "version": 1,
  "name": "Bug fix",
  "description": "Reproduce, fix, verify",
  "autonomy": "collaborative",
  "constraints": "Keep the public API",
  "stages": [
    {"title": "Reproduce the bug in a test", "check": "A test fails on the bug", "evidence": "test",
     "tests": "ParserTest"},
    {"title": "Fix the bug"},
    {"title": "Verify", "check": "The fix is reviewed", "signOff": "The developer approved the fix"}
  ]
}
```

One to 12 stages, in order. A stage's `check` becomes an acceptance criterion, met by tests (`"evidence": "test"`,
O4: an observed run of `tests`, or of every test of the folder), by another check Editora observes (C4: `"build"` with
optional `tasks`, `"analysis"` with `tasks`, `"diagnostics"`, `"artifact"` with `file`) or by the developer (`manual`,
the default); its
`signOff` becomes a criterion only the developer ticks: the *gate* the blueprint asks for, a stage's end the developer
signs. A stage with neither is a step in words. `objective.Recipe` reads and checks a file (pure); `RecipeLoader`
lists a project's, at most 50, each with its fingerprint (SHA-256 of the text, line ends aside, as for
`worktree.json`) or why it cannot be used.

**Version 2** (C9) holds the agents to the stages' order and adds `tools`, `artifacts` and `failsFirst` to a stage; a
version 1 file means what it did. See [C9](#c9-stages-in-order-policies-and-agent-files).

**It can only narrow.** A recipe has no field for the agent's permissions, its mode, its tools or commands, and a field
it does not know refuses the whole file, at the top or in a stage: `"permissions"`, `"mode"`, `"tools"` and the like
are refused, not ignored. Its `autonomy` caps the one the developer picked (`Recipe.cap`): a recipe that says
*autonomous* leaves *plan only* as it is; one that says *collaborative* turns *autonomous* into *collaborative*. Its
constraints are added after the developer's. Nothing in it runs: its words go to the objective and, through the brief,
to the agent's prompt. That is why it is asked about before it is used.

**Trust.** A recipe is offered only in a trusted folder, and used only as the developer approved it: the composer's
**Recipe** chip lists the project's recipes (read off the FX thread when the composer is switched on, its project
changes, the chip opens, or a session starts); in a folder not trusted every row is unavailable, saying so; a file
with a problem says what it is. Choosing one the first time, or once its file changed, shows every word it would add
(stages, checks and how each is met, sign-offs, constraints, the autonomy cap) and asks **Use Recipe**; declined, none
is chosen. The approval (project, file, fingerprint) is kept in `objectives/recipes.json` (`RecipeApprovals`), not in
the trust file: a new field there would bump its schema, and an older build sets aside a trust file of a newer shape,
and with it every folder's trust. A folder no longer trusted offers no recipe, whatever was approved. A tampered file
(its fingerprint changed) drops the choice when it is read again, and choosing it asks again; what a session starts
with is the text approved, never one read since.

**The objective** gets, when made: the recipe's criteria after the developer's, numbered on; its constraints after
theirs (`; `); the autonomy capped; and the recipe (`RecipeUse`: file, fingerprint, name, and each stage with the ids
of the criteria made for it). The brief lists the stages with what checks each, asks the agent to make them its plan's
first steps, in order, and says the recipe changes nothing of its permissions. The card shows *Recipe Bug fix · stages
met: 1 of 2*, then a line a stage: ✓ once its criteria are met, ○ while not, · for one nothing checks. Edit Objective
keeps the recipe; a criterion edited away leaves its stage not met.

**Compatibility.** `SCHEMA_VERSION` is 7, pinned again. An O8 build reads the index and ignores the recipe (the
criteria and constraints it made stay, as plain ones); if it writes the index, the recipe's stages are gone. A stage
that cannot be read is dropped alone.

**What O9 left out.**

- **Permitted tools, required artifacts and enforced order** per stage (blueprint §13): came in C9, for a version 2
  recipe.
- **Other evidence kinds**: build, analysis, diagnostics and artifact came in C4; coverage and review are refused.
- **`project.yaml`** of the blueprint's layout, and YAML. (Agents and policies came in C9.)
- **Settings to revoke an approval**: none; changing the file, or removing `objectives/recipes.json`, asks again.

## O10: roles and budgets

**A role** is a run that works on an objective beside its lead: a *tester* or a *reviewer* (`objective.Role`). The
card's **Add Role** menu starts one, with the lead's model or another its agent offers: a side session of the lead's
chat (docs/ade-side-sessions.md), started by the developer and not shown, in the lead's folder, with the lead's agent
and the lead's mode, never one the lead is not in. Its first prompt carries the objective's brief, then its role: the
tester writes and runs the tests that check the criteria and leaves the production code to the lead; the reviewer is
held in Plan mode (`planOnly`, as a plan-only objective's runs are, and started in it), reads the lead's changes and
reports findings with their files and lines. An objective has at most four roles; none is added once it ended or while
its budget is spent.

**They coordinate through what is already there.** A role is a run of the objective: its state moves the objective as
the lead's does, its test runs in the shared folder are evidence (O4), `objective_get` and `request_decision` answer it
as they do the lead. Its turn ends as a note to the lead, as any side session's does, and the note may wake the lead
for a turn of its own within the side sessions' limit on turns in a row; the lead's brief says which roles work beside
it and that their reports reach it so. The card lists the roles, each a link to its run, with its model by the name its agent gives it (the id while that
agent is not live, after a restart until its next prompt).

**A budget** (`objective.Budget`) limits the turns, the run time and the cost of all the objective's runs together;
each limit is optional, set with **Budget…** on the card, kept in the index. Turns count each ended turn of any run;
minutes are run time added up across runs, so two runs at once spend twice as fast; cost is what the agents report
(`usage_update`, each run's own running total added up, a total lower than the last one read as a new agent process
counting again). Tokens are not a limit: agents report how full the context is, which a compaction lowers, not what was
spent. The lead's brief says the budget and what was spent.

**Spent**, it is said once (`BUDGET` event, the limit named), and a working objective is paused for it
(`budget`): every running turn of its runs is stopped, as Stop does; the developer's prompts to its runs, and the notes
that would wake them, wait in the composer saying why; the card shows *Budget spent (turns): 10 of 10 turns. Raise it
to go on.* A run still listed as working while it is being stopped does not take the pause away, and a stop then keeps
the budget as the reason. Raising the budget keeps the objective paused until the developer's next prompt. A minute
limit is timed while a turn runs: a timer set for when the running turns would spend it, read again at each turn's
start and end, so no turn runs more than a moment past it; nothing is timed while no such turn runs. A turn limit
stops the next turn, not the one that spent it; a cost limit stops the turn whose report spent it. A limit already
spent when it is set is said and stops the runs the same way.

**Turns are heard from the lifecycle.** O4 read a turn's start and end from the transcript's `Busy`, but the chats'
logs never pass a `Busy` on to what hears them live, so the check an agent ran in its own shell was never kept in the
app (`AdeObjectiveEvidenceFxTest` fed `Busy` straight in). Turn start and end now come from the lifecycle's
`turnBegan` and `turnFinished`, which every turn goes through; the O10 FX test fails without it.

**Compatibility.** `SCHEMA_VERSION` is 8, pinned again. An O9 build reads the index and ignores roles and budget (the
role runs stay runs of the objective); if it writes the index, they are gone. A role of a kind this build does not
know is dropped, its run kept. `TranscriptEvent.Usage` carries the reported cost beside its text.

**What O10 left out.**

- **The Editora Agent's own cap.** Its turns are stopped like any agent's; its `maxSteps` per turn is not lowered to
  what the budget leaves.
- Ownership of files per role and a coordinator (both C8's now); roles started by the agent (`start_session` stays a
  side session with no role), and roles of an IDE window's run.
- **A role's own budget**: one budget covers all the objective's runs.
- **Roles** in Mission Control's rows (`objective_get` lists them since C8).

## C1: the objective's own views

From the [comparison](blueprint-comparison.md)'s problem 3 and [plan](comparison-plan.md) (E1). The card had grown
into the objective's whole page: plan, criteria, evidence, review, recipe stages, roles and events in one scrolled
box over the transcript. Now each view lives where the workspace bar always said it did:

- **Plan** (Plan pane): the plan's heading, the scope change, the steps with what they wait for and what checks them,
  then the recipe's stages. With no plan yet it says so. It works for a closed session too: it reads the store, not
  the session.
- **Changes** (Diff pane): a header of the files its turns changed, the lines added and deleted since the base
  (`git diff --numstat` against the base's tree, a new file Git does not track counted as all added) and the newest
  test run observed; then the review's groups, each with its own *+n −m*.
- **Tests** (Run pane): the criteria, each with how it is checked, its evidence and its fail-before; then the newest
  evidence.
- **Activity** (History pane): the objective's events, newest first. Since [C10](#c10-the-timeline) a timeline.
- **Context** (Files pane), since [C11](#c11-the-context-view): what fills the context, and the files pinned or left out.

Each part (`ui.AdeObjectiveSection`) sits at its pane's top over what the pane shows of the session, shows only while
the focused side's session belongs to an objective (a lead's or a role's), folds away by its heading, and scrolls past
45 % of the window's height. It is filled only while its pane is on screen, and read again as the pane comes on (the
review's fingerprints, the line counts, the events). The card keeps its line (outcome, state, criteria met), a waiting
decision, and opened: the views bar, **one status line** (autonomy and constraints · budget · recipe and its stages met
· each role, a link to its run) and the actions. Mission Control's Review link and the review notification open the
Diff pane with the card.

**Kept across restarts**: which cards are open, Mission Control's filter and its dense list, in
`objectives/view.json` beside the index (`ObjectiveViewState`, one per config): no part of an objective, so not in the
index, which an older build reads. An unreadable file is the defaults; ids the store no longer lists are let go as the
file is next written. Every way a card opens (the toggle, making, an edit, a decision, Mission Control) keeps it.

## C2: the lifecycle the blueprint draws

From the [plan](comparison-plan.md) (E3). The five states that were named but never entered now are, each by the
state machine (`ObjectiveTransitions`), so the rules stay in one pure place:

- **DRAFT**: *Save as Draft* under the composer's constraints keeps the objective typed with **no run**
  (`ObjectiveStore.createDraft`). Mission Control lists it with what needs you; opening it fills the start screen
  (outcome, criteria, constraints, autonomy, its project chosen) and Send starts that draft: revised to what the screen
  then says, then `Start` makes the new session its lead (a `STARTED` event) and it is READY, its brief going with the
  first prompt. The draft is held as composed meanwhile, as a composed objective is.
- **PLANNING**: a gated objective (collaborative or plan only) whose lead's agent is in its plan mode while a turn runs
  (`RunWorking(planning)`), and while its plan waits: an approval asked in Plan mode, or the plan the turn left waiting
  to be implemented (`RunWaiting(planning)`, reason *the agent asks*, with what needs you). Leaving the plan mode, or
  implementing the plan, makes it RUNNING. Autonomous objectives never plan.
- **PAUSING**: **Pause** on the card or in the palette, or **Stop** pressed on the lead's session, while a run works or
  asks. Pause stops every running turn of the objective; Stop the lead's. The runs' activity no longer moves it, and
  once their turns end (done, stopped or failed) it is PAUSED, the budget's reason kept when that was why. A quit
  while pausing is a pause by the quit, as before. **Resume** asks a paused objective's lead to go on (one prompt); a
  spent budget is raised first.
- **VERIFYING**: runs that are done, with a test run going in one of their folders (`RunDone(testsRunning)`, from the
  evidence recorder, which now knows which folders run tests) or a criterion checked by tests whose evidence is stale.
  It leaves when the run ends or the evidence is fresh: then ready for review. A test run started, or evidence gone
  stale, after the review began sends it back. Stale, it waits for someone to run the tests: Mission Control lists it
  with the reviews; it can be accepted with the criterion unmet, as before.
- **INTEGRATING**: **Accept and… Commit** or **Open PR** on the card or in the palette: accepted as Accept is (refused
  while busy, with criteria unmet unless confirmed), then integrating while the header's Commit… or Open PR… runs on
  the lead. A commit made completes it; a commit cancelled or refused puts it back to review (*Back to Review* on the
  card does too, nothing undone). The session's pull request, once the catalog has it, completes it.

**Review** in the palette opens the objective for review (the Diff pane, Accept focused). **`--harness`** is another
name for `--ade` (BLUEPRINT.md §1).

Pause with no turn running (its plan or question waits, its turn ended) pauses at once: no turn will end to finish a
pausing. A plan still waiting does not take back a pause the developer chose. While the start screen or Mission
Control covers a side, the side's card stays under it (a draft saved there brought it back over the screen).

C2 checked by hand on Linux (Xvfb, scratch config, fake agent's plan scenario, launched with `--harness`): the card's
Accept and… beside Accept, disabled while a decision waits; the Session menu's five new rows; Save as Draft and its echo
line; Mission Control's draft under Needs you; its row filling the start screen; Send starting it, *Planning · the
agent asks* with its plan waiting and Pause offered; a restart pausing it (interrupted); Resume sending its prompt, then
*Ready for review*. Two bugs found there, each fixed with a test that failed before: the card over the start screen,
and a pause that would never end while a plan waits.

No schema change: the states were stored by name since O1, the new reasons are strings, the `STARTED` event reads as
`OTHER` in an older build, and a draft's empty run list read by an older build is an objective with no run.

## C3: what a glance should tell

From the [plan](comparison-plan.md) (§3, §4, the workspace and Mission Control mockups):

- **The card's glance**: first on its status line, the lead's **branch**, the **files** its turns changed (the Changes
  view's count: `ObjectiveReview.files`, each file once, no Git call) and how full the lead's **context** is (the last
  context use its agent reported, `TranscriptModel.contextPercent`; left out until it says, and once the objective
  ended). Each only when known.
- **Mission Control's rows**: the files changed; the decision that waits, by its question (one line, cut at 60
  characters, *and n more* when several wait) in place of a count; and **how it ended**. Accept now completes it
  *accepted* (or *accepted with criteria unmet*), and Accept and… *committed* or *pull request opened*, each with its
  unmet variant: the reason the store keeps, so an older build reads a string. After the state, the row says *Merged
  into develop* when the lead's branch went back from the ADE (the header's words), else *Pull request #12*. Whether a
  pull request merged on its forge is not known offline: the row names it, the PR pane says its state.
- **The composer**: a **Budget** chip beside Recipe asks for the limits (the card's Budget… dialog) before the start;
  set, it says them (*Budget: Turns: 20 · $5.00*). They go with the objective as it is made (`ObjectiveSpec.limits`,
  a `BUDGET_SET` event after `CREATED`), with a draft too, and the next objective starts with none. The **Recipe** chip
  shows whenever the composer is on; with no recipe in the project its row **No recipes: create one** writes a
  starter (`.editora/workflows/feature.json`, never over a file: `feature-2.json` and on) and opens it in the IDE. It
  is listed once written; using it still asks, as any recipe does.
- **Suggested criteria** (E5: the objective's own agent): a new objective tool, **`suggest_criteria`** (at most 8,
  each one line of at most 300 characters), lead only: a role's call is refused. The brief says when to use it (its
  criteria do not say how to tell the outcome is reached, best in the first turn) and lists those waiting. Each waits on
  the card under the decisions, open or not, with **Add** and **Drop**. Add makes it a manual criterion after the
  others (a revision, as an edit is: the brief goes again); Drop forgets it. A text already a criterion or waiting is
  skipped; past 8 waiting the call is refused; an edit that types one in takes it off the list.

C3 checked by hand on Linux (Xvfb, scratch config, launched with `--harness`): the card's glance with the lead's
branch; Mission Control's rows with the files and the waiting decision's question; the composer's Budget chip, its
dialog and *Budget: Turns: 20 · $5.00*; the Recipe chip's *No recipes: create one* writing `feature.json` and opening
it. Two bugs found there, each fixed with a test that failed before: a long row made Mission Control's list wider than
the window (scrolled sideways: a row is now sized by the list and its detail wraps), and the starter opened an IDE
window but not the file when no IDE window was open (the file is now opened on its project's window, as a side pane's
*open in the IDE* is, once that window is built).

Schema 9: the suggestions are kept on the objective (`suggested`), which an older build would drop on its next write;
it copies the index aside first, as for every bump. The new reasons are strings and the new events read as `OTHER`.

## C4: evidence beyond tests

From the [plan](comparison-plan.md) (§9, the verification mockup). A criterion's menu now also offers:

| Checked by | Met when |
| --- | --- |
| **A test class or method** (`RetryPolicyTest#shouldLimitRetries`) | That class or method passed in an observed run, whatever else failed |
| **A build** (its tasks, or the usual build) | A run of those tasks on the folder ended with exit code 0 |
| **Static analysis** (its tasks: `spotbugs:check`, `lint`) | The same, for an analyser |
| **No new problems** / **No errors in the changed files** | The language servers answered for every changed file they check, and found none |
| **A file it makes** (`target/app.jar`) | The file is there and was written since the objective was made |

**Where the evidence comes from.**

- **Run Check** on the criterion's row (the developer's button; it becomes Stop): `AdeCheckRunner` runs the folder's own
  build tool, asks the language servers or reads the file, on a virtual thread, one at a time per folder, at most 30
  minutes. The files are read before and after: changed meanwhile, the run meets nothing.
- **An IDE window's runs.** `ObservedRuns` (one per app) hears the builds and test runs of every IDE window on an open
  objective's folder. With nobody listening no run is tapped.
- The ADE's own test runs, as before (O4).
- The agent's own build in its shell is shown as *reported*, and meets nothing. There is no new tool for the agent.

**What counts.**

- Evidence meets only a criterion of its own kind. A build is no test run, and a test run is no build.
- A build of one module (`-pl core`, `:app:assemble`) does not meet the folder's build, unless the criterion names that
  part. Its tests do count for a criterion on a class they ran.
- A build or an analysis is evidence for every open objective of the folder. New problems and a file's age are measured
  from one objective's own start, so they are evidence for that one alone.
- A run that cannot fail says nothing and is not recorded: `-fn`, `--dry-run`, `-Dspotbugs.skip=true`,
  `failOnViolation=false`, `--if-present`. Neither is a run that was stopped, or a tool that did not start.
- **New** problem: an error anywhere in a file the change touched, or a warning on a line it added or edited (the diff
  of the base's tree with the files now). A warning on an old line is counted, not new. At most 100 files.
- A file no server checks is named and skipped; if none is checked the check is refused, not passed. A file whose
  server has not answered in 5 minutes makes the check fail.

**The output.** The end of a run's output (120 lines, 8,000 characters) unfolds under its evidence row. It is kept
beside the index (`objectives/<id>.output/<evidence id>.txt`, for the owner alone), never in it, and goes with its
evidence. Colours and known secrets are taken out before it is written. Evidence a criterion rests on is no longer
pushed out by newer runs.

**What C4 leaves out.** Coverage and review as checks; Python and Node test files run by the IDE's file runner, test
runs with Test Results off, and the Run pane's own run configurations (none of them observed); watching the files.

**Compatibility.** Schema 10 (`kind`, `issues`, `methods`, `output` on evidence; new criterion kinds). An older build
copies the index aside first, as for every bump.

C4 checked by hand on Linux (Xvfb, scratch config, the fake agent, a small Maven project): *By the build* with a
compile error (*Verifying · a check is running*, Stop, then *Not met · the build failed, exit code 1* and its output),
the error fixed and run again (Met, the older run stale); *File Parser.class* with its size and hash; *No new problems*
with the real jdtls (7 s): an import added and never used is one new warning, Not met; a quit and a relaunch with all of
it read back; Maven `compile` run in an IDE window on the project is evidence and meets *By the build*. Found there and fixed: the
output opened at its first line, not its end (a test that failed before); a long file name squeezed the criterion's own
words (the same); the field's hint went as soon as it had the keyboard (CSS).

## C5: plan control

From the [plan](comparison-plan.md) (§5, the plan mockup). The Plan pane's objective part is now the developer's to
change, not only to read.

**A step's menu** (`⋯` on its row, or the box in the graph):

| Row | What it does |
| --- | --- |
| Add Step After… | A field opens under the step; Enter adds it, Escape closes it. *Add Step…* under the list adds at the end |
| Move Up, Move Down | Its place in the plan. Never ahead of a step it waits for |
| Do Again | A done step is to be done once more |
| Cancel Step | Out of the plan. Steps that waited for it now wait for what it waited for |
| Give To | The lead or one of the objective's roles |
| Show Changes of Turn N | The Diff pane on the turn that completed the step |

A row that cannot be used says why.

**Each change is a revision, with source *you*.** The heading says *revision 4, yours*. The log holds it by ids
(`PLAN_EDIT r4 INSERT s6`), never the step's words.

**The lead is told.** Changes wait on the plan (`Plan.untold`) until one of these, and the list says how many wait:

- *Tell the Lead* sends them now, and the lead goes on with the plan.
- The lead's next prompt carries them, whatever it is about.
- A call of `objective_plan` made without knowing them is refused, and the refusal carries them.

The note names each change and lists the plan as it is now. Two moves of one step are one line, and a step added and
cancelled before the lead heard of it is not mentioned.

**Until told, the lead's own list undoes nothing.** An agent in the middle of a turn sends its list again and again.

- An added step stays until the lead lists it, told or not.
- A cancelled step never comes back by the lead's list, and `objective_plan` is refused if it names one.
- A step to be done again stays not done, and moved steps keep their order, until the lead is told. After that its
  word counts again.

**Owners.** A step belongs to the lead or to one role (`tester`, `tester2`). The agent names it in `objective_plan`
(`owner`); a plain to-do list leaves owners alone. A step given to a role goes into that role's brief, sent again with
its next prompt. Nothing starts the role by itself: the lead hands the work over with `send_to_session`, or you prompt
the role.

**Checkpoints.** When a turn ends, each step it completed keeps that turn and the tree of its files
(`PlanStep.Checkpoint`), in a Git folder. The row says *files kept at turn 3*. Undoing to it is the turn's own undo, as
before. A step to be done again loses it.

***Expected failure*.** A step checked by a test criterion, said to be done, whose test failed an assertion on the old
code (O5), while another step is still to be done: its test is expected to fail until the change is made. It shows its
own sign and words, and is not counted as done. Once every other step is done it is amber again, as any claim.

**The graph.** *List* and *Graph* show over a plan with dependencies. Each step is a box under the last step it waits
for, with an arrow from each step to those that wait for it. The box has the same menu and says the same to a screen
reader, dependencies included. `PlanGraph` lays out the rows with no node; `AdePlanGraph` draws them.

**A bug found and fixed.** Since O10 a role's own to-do list replaced the objective's plan, and a role could set it
with `objective_plan`. The plan is the lead's: a role's list now stays its own, and the tool refuses a role.

**What C5 leaves out.** Dragging steps or drawing arrows; editing a step's words, dependencies or check from the menu;
starting a role when a step is given to it; that a role's brief is due is not kept over a restart (the lead's
untold changes are).

**Compatibility.** Schema 11 (`owner`, `mark`, `checkpoint` on a step; `untold` on the plan; `byYou` on its change). An
older build copies the index aside first, as for every bump.

C5 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Git project): an index of schema 10 read; a plan of
five steps, the two its turn completed with *files kept at turn 2*; a step added after another and told to the lead by
the button, its line in the transcript; a tester added and a step given to it; a quit, the stored plan given
dependencies and a run on the base by hand (the fake agent sends neither), and a relaunch: the expected failure, the
owner and the graph with its fork and join, and a box's menu. Found there and fixed, each with a check that failed
before: every step's row was as tall as a button, its `⋯` below its line; *Show Changes of Turn 2* showed the
uncommitted changes with no word when that turn had none to show.

## C6: decisions

From the [plan](comparison-plan.md) (§6, the decision mockup, E4).

**What a decision says now.** `request_decision` takes three more arguments, each optional:

| Argument | What it is | Shown as |
| --- | --- | --- |
| `affects` | Components it touches, at most 8 | *Affects: Schema, tests* |
| `blocks` | Ids of the plan's steps that wait for it; none when the whole objective waits | *Blocks: s2 Write the store* |
| `expires_in_minutes` | 1 to 10080 (a week); no limit without it | *Answer by 14:30…* |

A step that is not in the plan is refused. A blocked step shows its own sign, in amber, and the decision it waits for;
the brief and `objective_get` say so too. The agent is told to go on with the plan's other steps. The answer names the
steps it frees, and only those.

**Time limits never approve.** Once the limit passes with no answer the decision is *Expired*:

- What it blocks stays blocked, and Accept stays refused.
- When every decision the objective waits for has expired, the objective is paused with that reason. Resume asks for the
  answer instead of prompting the agent.
- The window says so, with a notification as for any wait on you, also when the asking session is closed.
- You can still answer. The agent may ask again, which is the same decision with a new limit.

The window sleeps at most five minutes at a time toward the limit, without a JavaFX timer: one that runs for hours would
keep the window drawing.

**Two ways to defer.**

| Button | What waits for it | The agent |
| --- | --- | --- |
| Defer, keep blocked | Stays blocked until you answer; a time limit no longer counts | Hears nothing, so it does no work |
| Defer, go on | Let go | Told to go on with what does not need it |

One kept blocked can be let go later. One the agent went on without is not blocked again.

**Mission Control's *Needs you* lists the decisions themselves**, over its objectives: first the one whose limit passes
soonest, then the longest asked, then the expired, then those kept blocked. The first is open, as the card shows it, and
is answered there. What you type stays while the list changes, here and on the card. Mission Control stays after an
answer, with the next decision open. ↓ from the search goes through the decisions to the objectives, ↑ back. *Open
Session* goes to where the agent asked. The search finds a decision by its question.

**Save as ADR.** The Activity view lists the decisions made over its events. *Save as ADR* writes one as a Markdown file:
its context, options, the choice, what it affects and its risk.

- It goes to the first folder that already has numbered records (`docs/adr`, `docs/decisions`, `doc/adr` and others in
  `DecisionRecord.FOLDERS`), else to `docs/adr`, in the folder the asking session works in.
- It is numbered after the highest there and never written over a file, nor outside the project through a link.
- The text goes through the window's redaction. The headings are English, the format's own.
- The row then links to the file. Nothing is committed.

**What C6 leaves out.** An `.adr-dir` file or a template of the project's own; an index of records updated; the Editora
Agent's own tool, as in O3; a decision kept blocked is not told to the agent in words (`objective_get` says `HELD`).

**Compatibility.** Schema 12 (`affects`, `blocks`, `expiresAt`, `adr` on a decision; statuses `HELD` and `EXPIRED`). An
older build copies the index aside first, as for every bump, and reads the new statuses as pending: still held.

C6 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Git project; the decisions put in the stored index
by hand, as the fake agent asks none): the card with what a decision affects, blocks and its limit; the steps it blocks
in the Plan pane; an ADR saved, its link shown in Files; a limit that passed while an answer was typed, the words and the
keyboard kept; both decisions answered from Mission Control with the session closed, and what the agent was told. Found
there and fixed, each with a check that failed before:

- A decision's row in Mission Control was half a window tall.
- A limit that passed with the asking session closed was recorded, but nobody was told.
- An answer being typed was lost when another decision was asked or the limit passed.
- Answering from Mission Control for a closed session left Mission Control.
- Any change of the covered session's record, such as its turn's end, put Mission Control away (since O7), and the start
  screen with the prompt being typed in it (the same code is on master).

## C7: review hunk by hunk

From the [plan](comparison-plan.md) (§8, the review mockup).

**What the agent says.** A step of `objective_plan` takes two more arguments, each optional: `intent`, what it is for in
a few words (at most 60 signs, shared by the steps that serve one purpose), and `why`, its reason (at most 500). Left
out, a step keeps those it had. The brief asks for both, and `objective_get` gives them back.

**Two more groupings.** *By intent* gathers the steps that share an intent, upper and lower case aside, and leaves the
rest under *No intent given*. *By agent* has the lead's changes, then each role's. The review opens by intent when the
plan has intents and you chose nothing. Each group says its steps, its criteria and each *Why*.

**Show Changes** unfolds a group's changes since the objective began, hunk by hunk, only those its turns made. Each hunk
says its lines, which agent made it in which turns, and which other groups it is part of.

| Case | What is shown |
| --- | --- |
| Two groups changed the same lines | The hunk, whole, in both; each names the other |
| Changed while no turn ran, by you for one | *Changed outside this objective's turns*, in each group that has the file |
| A turn from before C7, or with no checkpoint | *Turn not known*, in each group that has the file |
| Binary, too large, or past the limits (60 files, 1M characters) | Said so, with the file's link to the Diff pane |

**How a hunk gets its turns** (`ui.AdeHunkOrigins`, pure). A turn's record keeps the trees of its start and end
checkpoints. A file is followed line by line through those trees in the order of time, so a line keeps its turn when
others move it. What changed between two trees belongs to the turns that ran then; with none, to nobody. Two agents that
ran at once share what changed while both did: Git cannot tell them apart.

**What belongs together.** Two groups hang together when they share a hunk, or when one adds a name that a changed line
of the other uses (a name of code only, shared by 2 to 8 hunks). The group then says *Review together with*, and each
hunk links to the others. Accept marks its own group only, and names the ones still to review with it. Request Revision
tells the lead the lines, and which changes to keep working.

**Per hunk.** *Open in Editor* opens the file at the line in the IDE window. *Inspect* asks the language server, started
for the folder as C4's diagnostics check does, for:

- the errors and warnings on those lines;
- what they declare, or what they are in, and who refers to it, each a link to the Diff pane or the IDE.

Nothing is asked until you press it. Each thing the server did not say is said to be unsaid, never shown as none. The
answer goes when a file changes, and the asking stops when the pane is hidden.

**What C7 leaves out.**

- A file accepted is still compared whole: a change elsewhere in it asks for another look.
- No accept or revert per hunk; the Diff pane has revert.
- Names link hunks by their text, not by the language server: a name two things share may link them.
- Folders with no Git have no hunks.

**Compatibility.** Schema 13 (`intent`, `why` on a step; `startedAt`, `startTree`, `endTree` on a turn). Older turns
show as *Turn not known*.

C7 checked by hand on Linux (Xvfb, scratch config, a Git project; the turns and their trees put in the stored index by
hand): the review by intent with its reasons, a group's changes unfolded, a line two agents changed shown in both groups,
a change by hand shown as nobody's, Inspect answered by the real Java language server and the server stopped after,
Accept naming the group still to review, by agent, a hunk opened in the IDE. Found while building it and fixed, each with
a check that failed before:

- The words of a revision's note being typed were lost when the review was filled again (since O8).
- The activity list cut a review's event at the first `=` and would have shown an agent's id.
- A file opened in the IDE from the ADE with no IDE window on its project yet was not opened (also on master).
- Every file the ADE opened in the IDE at a line had the caret one line below it (also on master).
- The plan graph's column names were in an ink too faint to read (since C5).
- The Budget dialog was built without the shared dialog styling (since O10).
- A hover card asked for while the window had yet to settle opened in the wrong place and closed itself (also on
  master; found as a flaky test of the Files viewer).

## C8: roles with steps, files and reports

From the [plan](comparison-plan.md) (§7, the agents mockup, E8).

**A coordinator** is a fourth kind of role, at most one an objective, started from **Add Role** and held in Plan mode:
it reads, it does not edit, and the lead stays the one who implements. Its tool `objective_assign` gives steps of the
plan to the lead or a role, with the files each is to change. All of a call is kept or none: an unknown step or role, a
step that is done, or a call by anyone else is refused with the reason. A role given a step begins it, also when its
session was closed; the lead hears who has what with its next prompt, and the plan says who gave it.

**Files of a step.** `objective_plan` and `objective_assign` take `files`: a path, a folder, or a pattern (`*` in one
folder, `**` in any). A role's edit outside its own steps' files is an amber line on the card with **Show** and
**Allow**; nothing is blocked. A role whose steps name no files is held off the files of the others' steps only. The
lead is never named. In a shared folder a file another run changed at the same time is not named: whose edit it was is
not known.

**A tester in its own worktree.** In a Git project *In Its Own Worktree* is ticked in the Add Role menu. The worktree
starts from the lead's files as they are, uncommitted ones too. The card says how many files the tester has to merge,
with a menu:

| Row | What it does |
| --- | --- |
| Merge into the Lead’s Files | Merges what it changed into the lead's folder, uncommitted; what was staged stays staged |
| Update from the Lead’s Files | Brings the lead's files into its worktree, its own changes kept (also done before it begins a step) |
| Show Its Changes | Opens the Diff pane on its session |

No commit is made on any branch and no stash is used. When both changed the same lines nothing is written, and *Ask the
Role to Resolve* puts both sides in the tester's worktree and prompts it. A file that changes while a merge runs is
never overwritten: the merge then stops and says so. Until merged, the tester's changes are not part of the review, its
test runs meet no criterion (they do once the lead's files are the very ones they ran at), and Accept asks first.

**Reports.** Each role's reply at the end of a turn is kept with the objective, listed in the Activity view and read
whole by an agent with `objective_get` and the report's id. The lead still gets its note.

**What C8 leaves out.**

- Only a tester works apart; a reviewer and a coordinator only read, in the lead's folder.
- A role's worktree and branch stay when the objective ends; they are removed as any session's are.
- An edit outside a role's steps is said after the turn, not stopped before it.
- The coordinator does not start roles; only the developer does.
- The folder must be in a Git repository; in others a tester shares the lead's folder, as in O10.

**Compatibility.** Schema 14 (`folder`, `base`, `mergedAt`, `allowed` on a role; `files` on a step; `by` on a plan
change; `apart` on a test run; `artifacts`). A C7 build reads the index and drops what it does not know, a coordinator
included, if it writes it.

C8 checked by hand on Linux (Xvfb, scratch config with the MCP server on, the fake agent's plan scenario, a project in
Git): a tester started in its own worktree with an edit the lead had not committed; after a restart the coordinator's
own relay command called `objective_assign`: one unknown step kept none, the lead's call was refused, a good one had the
closed tester resumed and told its step; a file outside its steps in amber, Allow kept after a restart; a merge with the
same lines changed wrote nothing, *Ask the Role to Resolve* put both sides in its worktree, and merged after with no
commit and no stash; the reports in Activity; Accept with a file not merged asked first. Found while testing it and
fixed:

- The ref that kept a role's first files before its session had an id stayed for good (with a test that failed before).
- The grayed *Coordinator* row did not say why, and the new rows were not counted by the menu guard.
- One step was given with *Do them now*; the merge menu's arrow touched its text.

## C9: stages in order, policies and agent files

From the [plan](comparison-plan.md) (blueprint §13, E6: the files stay JSON).

**A version 2 recipe** is worked in order, and a stage may say more:

```json
{"title": "Write a test that fails without the change", "check": "A test checks the new behaviour",
 "evidence": "test", "failsFirst": true, "tools": ["edit", "run"], "artifacts": ["docs/plan.md"]}
```

| Field | What it does |
| --- | --- |
| `tools` | What the agents may do in the stage, beyond reading: any of `edit` (files), `run` (commands, builds, other sessions), `web`. `[]` is reading only; left out, no limit |
| `artifacts` | Files the stage leaves, each a criterion of its own. Editora looks for them as a turn ends |
| `failsFirst` | For a stage checked by tests: the next stage opens once that test was seen to **fail**, not once it passes |

In a version 1 file these fields are refused, with a message that names version 2. The starter recipe is version 2.

**The stage the work is in** is kept with the objective. The next one opens when everything the stage asks for is
settled: its check, its files, its sign-off. A stage that asks for nothing ends when its plan steps are done or a step of
a later stage begins. It never goes back by itself; the developer moves it with the **Stage** menu in the Plan pane, or
picks *Stop Holding to Stages*. The agent is told the stage with its first prompt and with the next prompt after a change.
`objective_plan` takes a step's `stage`; a plan that leaves it out, names one there is not, or begins a step of a later
stage is refused with the reason, and the plan kept stays as it was.

**Approving the agent's plan is not the sign-off.** A stage's `signOff` is the recipe's wording, so Editora does not mark
it. When a plan is approved while its stage still waits for one, the status line says so, with a link to the criteria.

**A policy** is `.editora/policies/<name>.json`: an `autonomy` cap, `constraints`, `tools`, and `protect`, the files no
agent may change (a path, a folder, or a pattern). Any number can be chosen; they hold from the first stage to the last.

**An agent file** is `.editora/agents/<name>.json`: a `role` (`implementer` is the lead), `instructions` and `tools`. The
lead's is chosen in the composer; the others are rows under their role in **Add Role**. It has no model and no mode.

**Trust** is as for a recipe (O9): a trusted folder only, every word shown and asked about the first time and whenever
the file changes, approved by SHA-256 of the text. An unknown field refuses the whole file. Approved policies are chosen
beforehand for a new objective, and can be switched off there. An objective keeps the rules it started with; so does a
draft.

**Limits only add up.** A run may do what its stage, every policy and its own agent file all permit. None of it answers a
permission question or changes the agent's mode: what is left still asks as before.

### Where a run is held

| Agent | How |
| --- | --- |
| Any | Editora's MCP tools and files written through Editora are refused, with the reason and what opens the next stage. A permission request is refused too, with no reason (a request's answer carries none; the agent was told its limits), and the transcript says so |
| Claude Code (CLI) | Its own tools too, by a hook before each edit, command, web and MCP call |
| Editora Agent | Its tools too; the ones not permitted are not offered to the model |

**What this cannot do.**

- An agent allowed to `run` can change files with a command. Editora does not read commands to guess.
- Another agent's own tools are held only where it asks Editora or writes through it.
- So each turn's changed files are checked as it ends. A file that was not permitted is named in the status line and in
  the Activity view. It is said, not undone; the list can include an edit the developer made during the turn.

**What C9 leaves out.** `project.yaml`; a tool list by name (the three classes are what every agent has in common);
going back a stage by itself when a criterion is lost; a way to list or revoke approvals.

**Compatibility.** Schema 15 (`ordered`, `at`, `since`, `policies`, `lead` and the stage fields on a recipe; `stage` on a
step; `profile` on a role). A C8 build reads the index and holds no run to a stage; if it writes it, the new fields go.

C9 checked by hand on Linux (Xvfb, scratch config with the MCP server on, the fake agent's plan scenario, a project in
Git with a recipe, two policies and two agent files): a policy with an unknown field grayed; each question with every
word; a second objective asked nothing. Through the agent's own relay, `edit_buffer` was refused in stage 1, and
`objective_plan` with a step begun in stage 3 and one with no stages; a good one was kept, and the stage survived a
restart. A protected file changed by the fake agent was named. A tester started by its file, in its own worktree. Found while doing it and fixed: approving the plan left
the agent held with nothing said, and that notice stayed after the sign-off.

**Not tried:** a real Claude Code CLI. Its hook was tested with scripted transcripts only.

## C10: the timeline

From the [plan](comparison-plan.md) (blueprint §10).

The **Activity** view is the objective's timeline: its events and the **points** its files are kept at, newest first,
under the plan step each belongs to. It lists 50 entries, and *Show Older* adds 50. New events: the plan approved, files
put back, another attempt started. A check's event now says what it found, so a failure reads as one.

| Point | Its files |
| --- | --- |
| Start | Those before the first turn (the base, O5) |
| Turn *n*, or *role* · turn *n* | Those a turn left (H4's checkpoint) |
| Before restore *n* | Those a restore replaced |

A point opens by a press, one at a time.

**Compare** shows in the Diff pane what differs between it and the files now, the files before that turn, or any other
point. The older is always on the left. It is read-only, as a commit is there: nothing to keep, undo, mark or comment on.

**Restore…** puts the files of the lead's folder back to the point.

- It asks first: the files that change (12 by name), the steps to be done again, and the roles' merged work it takes back.
- The files there before are kept as a point, so going back is undone the same way. The newest 20 are kept.
- Not touched: the index, HEAD, branch, commits and stash; ignored files; and, when the session's folder is below the
  repository's top, everything outside it. What the work did elsewhere (a database, a service) is not undone, and the
  question says so.
- A step whose work goes is to be done again. The restore keeps which turn's files had done it, so going to any point
  that has that work makes it done as it was. Each run in that folder is told with its next prompt.
- It waits: not while a session works in that folder (or above or below it), not with unsaved files in an IDE window,
  not on an ended objective. A file that changes between being read and being written stops it with nothing written.
- A role's point in a worktree of its own cannot be put back here: what it and the lead have of each other would no
  longer be true. It can be compared and forked from.

**Fork from Here** starts another attempt, the blueprint's Spring Retry against Resilience4j: a session in a worktree of
its own with the files of that point, leading an objective of its own. It has the same outcome, constraints, criteria,
recipe, limits and base, with nothing checked, no decisions, no roles, and the plan as it stood there (no step in
progress: nobody is at it yet). From a turn of the
lead's it has the conversation up to that turn too, where the agent can copy one. It waits for the developer's first
prompt, which brings the brief and says it is another attempt. Each links to the other. An ended objective can be forked;
its lead session has to be open in the window.

**What C10 leaves out.** Comparing two attempts side by side (C13); putting back single files (the Diff pane undoes a
hunk); a point made by hand. A step is done or not by the turn that finished it, not by reading its files: one whose work
was then changed by hand is not noticed.

**Also changed.** The Activity view lists the two newest reports, with *Show Older* for the rest: six of them pushed the
timeline out of sight. In the Diff pane, what a commit or a comparison is called has a row of its own: beside the count
and the buttons neither could be read.

**Compatibility.** Schema 16 (`history`: the restores and where a fork came from). A C9 build reads the index; if it
writes it, the new field goes, and the kept files with it from the timeline (their Git refs stay). A checkpoint goes when
its session is deleted or archived; its point then says the files are no longer kept.

C10 checked by hand on Linux (Xvfb, scratch config, the fake agent, a project in Git, objectives a C9 build had written):
the timeline by step, with a tester's points; a turn compared with the files now; files put back to an earlier turn and
forward again, the index, branch and ignored files left; a fork with that turn's files and the link to it; Fork grayed
with its reason while the lead session is closed; after the last restore the lead told once, with its next prompt. Found
while testing it and fixed: a step done again forgot which turn did it, so a later fork had it done without its files;
one finished without ever being in progress was not done again; reports hid the timeline.

**Not tried:** a real Claude Code CLI, whose conversation a fork copies.

## C11: the Context view

From the [plan](comparison-plan.md) (blueprint §11).

The card's sixth view, over the Files pane. It is about the session shown, or the lead when that is no run of the
objective; the other open runs are one line each, with how full they are, and open by a press.

| Part | What it says | Where it comes from |
| --- | --- | --- |
| How full | Used and whole, with the agent's own categories | Reported by the agent; with no report it says so |
| Of its messages | Prompts, replies, the brief, the files read, and the rest | **Estimated**: four characters a token, since the last compaction; the files by their size now |
| Cost | What the session has cost | The agent's count |
| Pinned and left out | Those files, and the project's rule files | The objective |
| Files its tools named | Read, asked about (symbols) or changed, in which turns, newest first; *before the last compaction*, *outside the folder* or *not there now* where it is so | The transcript, and the files |
| Compactions | Each, with its size before | The transcript |
| What its agent is told | The brief as it is now | The same text the prompt brings |

**Pin** makes a file one the runs work from: they are told to read it before they go on. **Leave Out** keeps a file or a
folder away from them. Both are in the view's rows, in the file tree's menu, and as two commands.

- They are the objective's, so every run and role has them, and a fork takes them over. At most 20 pinned, 50 left out.
- A run hears of a change once, with its next prompt, and in every brief, so again after a compaction. The line under
  the prompt says it went.
- What it read before stays in its context. The view says so: nothing here claims to take anything back.
- The project's rules are never left out: `AGENTS.md`, `CLAUDE.md`, `.editora/`, `.claude/` and the like, also when a
  folder around them is. A pinned file in a folder left out is pinned.
- A button that cannot act stays, with its reason as tooltip and on the status line.

**What is refused, not only told.** A left-out file is refused to the file tools: the Editora Agent's, Claude Code's
`Read` (a hook before each one, there only while objectives are switched on), what Editora's MCP server answers a chat
with (a buffer, the selection, an open file as a resource, an earlier revision), and an ACP agent's
`fs/read_text_file`. A link to it is refused too. **Not** stopped: a command the agent runs (`cat`, `grep`) and the lines
a search finds. The brief tells it not to, and that is all. If Claude Code's hook itself fails, the read goes through. So
this is a way to keep the context clean, not a wall around a secret.

**Secrets.** A file's row counts the values in it that look like secrets and never shows one; the file's text is not
kept. Its tooltip says what follows: only the Editora Agent has such values hidden, any other agent that reads the file
sees them. In the brief shown they are hidden, as they are in the one sent.

**What C11 leaves out.** Unpinning takes nothing out of a context (no agent offers that). Files the developer attached
to a prompt, the results of searches and what subagents read are not listed as files. Symbol lookups are marked, not
made: retrieval by symbol is the agent's own choice, through Editora's language-server tools.

**Compatibility.** Schema 17 (`context`: pinned, leftOut, untold). A C10 build reads the index; if it writes it, the
pins go.

C11 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Git project): an index of schema 16 read; a prompt
whose agent read three files, then the view: 60k of 200k, the categories, the estimate, the cost, `AGENTS.md` as a rule
file, the three files with their turn, one with *possible secrets: 1*; one pinned and that one left out, both in the
index; the tree's menu with both commands; the next prompt told the agent once, and its read of the left-out file came
back refused with the reason; a compaction listed, the files read before it marked so, the brief sent again with both
files in it; a restart. Two things found there: the view's headings read as its notes did (now bold), and the view of a
closed session said that its tools had named no file and that it was not compacted, which it cannot know; it leaves
both out now, with a regression test.

**Not tried:** a real Claude Code CLI, so its `Read` hook is checked only against an exchange written by hand after the other hooks' ones.

## C12: perspectives and Take Over

From the [plan](comparison-plan.md) (blueprint §12).

**The switch.** Both windows have *IDE | ADE | Hybrid* in their title bar (in the IDE's toolbar where the system draws
the title bar). It shows windows and changes nothing else: agents, tabs, terminals and projects stay as they are.

| Side | What it shows |
| --- | --- |
| IDE | The IDE window. In an IDE window in Hybrid: the strip goes |
| ADE | The ADE window |
| Hybrid | The IDE window on the folder the objective's lead works in, with the objective's strip over the editor |

**The strip** has the outcome, the state, the step its lead is at, the worktree or project, a field that sends to the
lead, Take Over or Resume, and Show in ADE. A decision that waits is named and answered in the ADE. From an IDE window,
Hybrid takes the open objective that works in that window's folder, the one changed last when several do; with the ADE
closed it opens it, since the ADE window runs the agents. The strip goes when the ADE closes, when its window turns to
another folder, and by its own close button.

**Take Over** gives the developer the files of the lead's folder:

1. The running turns are stopped. The objective is *pausing*, then *paused · you have the files*.
2. Once every turn has ended, the files are kept as a Git tree under `refs/editora/objectives/<id>/taken`, and the IDE
   window opens on the folder in Hybrid.
3. Until Resume, prompts to its sessions are held, and the agents' editing and running tools are refused with the reason.
   Reading is not. No role starts, and a decision is not answered, since its answer would go to a waiting agent.

**Resume** reads what changed since that tree:

- The runs in that folder hear of it once, with their next prompt: at most 40 files by name, the done steps whose files
  they are, that checks from before are out of date, and to change the plan when it no longer fits. A role in a worktree
  of its own hears nothing: its files are not those.
- The lead is asked to go on when it was at work (or paused) at Take Over. Otherwise the objective goes back to ready,
  verifying or review, and the note waits for the next prompt.
- Evidence goes stale as for any change of the files ([O4](#o4-evidence)); done steps are named, not reopened.
- It is refused while IDE windows hold unsaved files there: the agents would not see them.

**Show My Changes** is that comparison in the Diff pane. Accept stays allowed while the files are the developer's, and
ends the Take Over. It lasts through a restart; one the quit cut short goes on at the next launch.

**What it cannot stop.** The pause is the end of the turn, with the writing tools refused after it. A program an agent
left running by itself goes on, as does anything Editora does not see; the card and the strip say so. Where the folder is
in no Git repository, the changes cannot be told: the agents are told to read the files again.

**The worktree is always named**: on the card's line (*Worktree: …* or *Project: …*, the path in its tooltip), in the
strip, in the session header's chip and the IDE's title, and as the branch in Mission Control.

**Found on the way.** A copy of Git's index was newer than the index. Git reads a file again only when it is as new as
the index, so a file changed to one of the same length in the second of the last Git command was taken as unchanged:
evidence, turn checkpoints, an agent's turn baseline and the timeline could hold the old text. The copies keep the
index's time now (`GitIndexCopyTest`).

**Compatibility.** Schema 18 (`handover`: taken, returned). A C11 build reads the index; if it writes it, an objective
taken over is only paused, and its agents are not told what changed.

C12 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Git project), light and dark: an index of schema 17
read; a running turn of an objective in its own worktree taken over from the card, the IDE window opened on the worktree
with the strip; a file changed by hand, shown alone in the Diff pane; Resume in the strip, the agent told that file and
asked to go on; a restart, then Hybrid from the ADE's title bar, a prompt sent from the strip, and back to IDE. One thing
found there: beside an open pane the card's line cut the outcome to *…* for the worktree's name; it keeps both now, with
a regression test.

**Not tried:** a real Claude Code CLI; macOS and Windows.

## C13: coordination extras

From the [plan](comparison-plan.md) (blueprint §14). Every agent turn here is a visible session's of the objective, its
lead's or the new one's, and counts against its budget (E5). Nothing asks an agent in the background.

**Conflict Radar.** `ConflictRadar` compares the open objectives of one project, from what the store has: no Git, no
disk. It is computed again only when an open objective changed.

| What it finds | Where it is said |
| --- | --- |
| Files two objectives both changed, in the same folder or in two | A line on both cards, open or not, amber, with the files and Show; *Shared files: n* in Mission Control; each run is told once, with its next prompt |
| Files one plans (a step's files, not done) and the other plans or changed | A line on the open card, not amber |
| Files two runs of one objective changed in different worktrees, not merged yet | A line on its card |

Attempts at the same objective are not compared here, since one of them is kept. Which files a run was told of is kept in
memory: after a restart it is told once more.

**Hand Off To** (the card's More menu, or a command) has another agent or model lead the objective. A new session starts
in the folder the lead works in, and its first prompt carries the brief, the files changed so far, the decisions made,
the roles' reports, the files the developer changed by hand, and what the earlier lead said last, marked as not checked
(read from its log when its session is not open). It plans first when an objective with gates
has no plan and no changes yet. The state, plan, evidence, review and budget stay. The roles' notes go to the new lead,
and so do the answers to decisions the earlier one asked. The earlier session stays open: each prompt tells it that
another session leads, and its plan is not taken. Refused while an agent works, while the files are taken over, while
integrating, and once the budget is spent.

Two sessions then share one worktree. The worktree cap counts it once, and neither the cap nor an archive or delete
offers to remove it while the other session is not archived.

**Another Attempt With** starts the objective again with the same agent or another, in a worktree with the files from
before the first turn, and sends it to work. The card says *Attempt 2 of 3*. With several attempts the Diff pane's
objective part lists them: agent and model, state, criteria met, the newest observed test run, files, turns and cost.

- **Compare** shows the differences between two attempts' files in the Diff pane.
- **Keep This One** asks, then cancels the others that are open. Their sessions, branches and worktrees stay. Refused
  while one of them works.

**Artifacts** replace the reports in the History pane's objective part: the plan, the roles' reports, the decision
records, the output of checks and the documents the objective's turns changed (by their ending: Markdown, AsciiDoc, SVG, PDF
and the like), the newest first, with a filter by kind. Texts unfold there; files open.

**Explain**, on a review group and on each hunk, asks the lead what the change does and why, naming the files and lines.
It is told to change no file. That is an instruction, not a block: its mode and limits are the session's own.

**Compatibility.** No schema change: a hand-off adds a run to `runIds`, and an event a C12 build reads as unknown. A C12
build takes the first run as the lead again for some actions.

C13 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Git project), light and dark: an index of C12 read; a lead handed
off in its worktree, also from a session open only from its log after a restart; the new lead's plan approved; another
attempt started, compared and shown; one kept and the other cancelled with its reason; the radar's lines and Show;
Explain on a group and its button on each hunk; the artifacts and their filters; the commands; Mission Control; the
earlier lead archived, its worktree kept. Found there, and fixed with regression tests:

- Explain squeezed a review group's title to one letter per line in a narrow pane. It is on the line that wraps now.
- The hand-off left out the files changed by hand, and after a restart what the earlier lead said last.
- The artifacts command said nothing when there was none yet.

A test that failed once led to one more: letters typed in a revision's note before its first frame lost their caret.

**Not tried:** a real Claude Code CLI; macOS and Windows.

## C14: metrics

From the [plan](comparison-plan.md) (blueprint §16, E7). Local only: read from each objective's own event log and
budget on this computer, and nothing is sent. Each metric is a count or a time the log shows, never a score or a
percentage. `ObjectiveMetrics` reads them:

| Metric | From the log |
| --- | --- |
| Interruptions | Decisions asked (`DECISION_ASKED`), and the other questions: each time a run waited on a permission, a question or a plan (a state change into waiting for `asked`) |
| First review after | From its start (made, or a draft started) to the first time it was ready for review |
| In review | How long it was ready for review, every time added up, until now while it still is |
| Revisions asked | Review groups sent back |
| Criteria met the first time | Of the criteria judged met or not met, how many were met when first judged; a stale mark is no judgement |
| Turns, worked, cost | Its budget's, limited or not |

**Where it shows.** Mission Control gets a **Metrics** switch beside Dense. On, each row shows its metrics in place of
its detail, and the filter and search still apply. Over the list, a line says that it is measured on this computer, then
*the usual*: each metric's median over the objectives that ended (completed, failed or cancelled), with how many. It is
a baseline, not a target (§16: "establish baseline before setting numerical targets"), so nothing is called good or bad.
Criteria are added up over the ended objectives (*3 of 4*), not averaged. The logs are read off the JavaFX thread when
the switch is turned on, and again only when an objective changed since. The objective's Activity view (History pane)
starts with a *Measured* line, from the log it already reads for the timeline.

**What it leaves out.** The blueprint's other measures: recovery success and escaped regressions are not in the log, and
a regression found later is not tied back to the objective that let it through. Verification coverage is the criteria
count Mission Control already shows. The switch is not kept across restarts. Permission requests are not told apart from
questions and plans: the reconciler sees only that a run waits.

**Compatibility.** No schema change: it only reads what O1–C13 write.

C14 checked by hand on Linux (Xvfb, the scratch config of C1–C13 with six objectives, the fake agent), light and dark:
Mission Control's Metrics switch, its rows and the usual, with the filters, the search and Dense; the Activity view's
line. Every number matched the logs read again by a separate script. Found there, and fixed with regression tests:

- With Dense on, the metrics line, longer than the row, cut each outcome to a few letters. The outcome now keeps its
  words up to half the row.
- An objective left in review for days read *54 h 3 min*; from a day on it reads in days and hours.

The related window tests found a flake in `AdeObjectiveRolesFxTest` (O10), fixed in the test: it read the turns spent
when the three sessions were idle, but a role's note not yet heard still woke the lead for one more turn, and a turn that
ended is counted on the store's chain after. It now waits for every note to be heard and for the chain to pass the
turns, then sets the limit; five runs in a row passed.

**Not tried:** a real Claude Code CLI, whose permission requests would count as other questions; macOS and Windows.

## Not built in O1 (from the plan)

- The **side pane**. `AdeWindowState.PANES` is a static list read by menus, commands, keymaps and saved state; a
  pane that exists only with the switch on would leak into switch-off behaviour. The card replaces it.
- The **row mark** in the session list.
- Command ids (replaced by idempotency by effect, above). DRAFT (Make goes straight to READY; drafts came in C2).
- Evidence, verification, MCP tools, Mission Control, roles: later steps (gap-analysis.md section 9).

## Tests

| Test | Checks |
| --- | --- |
| `ObjectiveTransitionsTest` (38) | Legal and refused transitions, ended states only by the developer, a run's earlier DONE/FAILED leaves READY, revisions keep criteria by text |
| `ObjectiveReconcilerTest` (5) | Ranking of runs, restart pause, ended objectives left alone |
| `ObjectiveStoreTest` (13) | Restart round trip, seq continues, owner-only, torn line, one open objective per session, corrupt and newer index, chain order and quit wait |
| `ObjectiveBriefTest` (3) | Brief text, redaction, the autonomy line |
| `AdeObjectivesFxTest` (3) | Fake agent end to end: brief once with its line, Running → Ready for review once per turn, criterion on the card, Accept unmet asks and records; restart pauses and resends an unsent brief, card shown over the read-only view; switch off: no objectives, command, menu row or folder |
| `AdeObjectiveComposerFxTest` (5) | O2 with the fake agent's plan scenario: from the start screen the first prompt is the outcome with the brief; plan only starts in Plan mode though Ask was picked, refuses the mode picker, puts back the agent's own switch, answers "Ready to code?" with keep planning and shows its plan; collaborative starts in Plan mode and implements in the mode picked; autonomous starts in the mode picked; plan only is not offered for an agent with no plan mode; a worktree that cannot be made puts back the criteria, constraints and budget with the outcome, and Start without a worktree takes them; switch off: no composer |
| `ObjectiveTransitionsTest` decision cases (7) | A turn's end holds while a decision waits; asked between turns it waits at once; silence (a restart, a stop, another turn, a month) never answers it; the same question is the same decision; at most three; an answer is recorded once and releases; a deferred one stops holding and is answered later |
| `ObjectiveStoreTest` decision cases (2) | A pending decision survives a reload with all it said, its text kept out of the log; an unreadable one skips its objective, as a bad criterion does |
| `McpChatsTest` objective cases (2) | The tools are listed and callable only for a chat of a window with objectives; their parameters; `request_decision` returns at once and checks its options, recommendation and limits |
| `AdeObjectiveDecisionsFxTest` (4) | O3 end to end with the fake agent: asked, the objective waits and the card shows it; an option chosen on the card is recorded and goes to the run that asked; defer, then answer later; a pending decision survives a restart untouched and its answer resumes the closed run; refused for a chat with no objective; switch off: not offered |
| `ObjectiveEvidenceTest` (13) | O4 rules: only a passing observed run at known files meets a test criterion; a report never does (not even one newer than the observed run, saying every test passed at these files), nor the developer's tick; a run of one class does not cover every test; a named class is met when it passed in a run, whatever else failed; files read afresh make a run stale, another folder's or an unreadable read do not; a new run at other files stales the older; moved or unread files meet nothing; one run recorded once, the oldest dropped past 20, ids not reused; changing the check re-decides at once; a revision keeps the check |
| `ObjectiveStoreTest` evidence cases (3) | Evidence, kinds and checks survive a reload, names kept out of the log; a stored status is read again from its evidence; an unreadable run is dropped, its objective kept |
| `ObjectiveBriefTest` evidence case (1) | The brief names the test criteria and what must pass, and that only observed runs meet them |
| `TurnEvidenceTest` reported case (1) | The last finished check of a turn is what it reports |
| `AdeWorkspaceRevisionsTest` (6) | Real Git: the same files the same tree, an edit another, put back the same again; a new file counts, an ignored one does not; a subfolder's tree ignores changes elsewhere; the repository's index, status and stash untouched; no repository or folder is unknown; an empty folder is the empty tree |
| `AdeObjectiveEvidenceFxTest` (5) | O4 end to end with the real test runs (build faked, report read), real Git and the real store: a passing run meets the criterion at the files it ran at, an edit then opening the card makes it stale, a failing run at the new files does not meet it; Accept reads the files first and asks for the override; a run started before its folder was followed is not recorded; the agent's own `mvn test` is kept as reported and meets nothing, and a turn holds only its calls in flight; every criterion's menu sits at the right edge on its first line |
| `FailBeforeTest` (10) | O5 classification: an assertion wins over errors, before or after them; errors only are not an assertion; a test that does not compile on the old code (Maven, Gradle, javac output) told apart from old code that does not, and from a build that failed with no file named; passes only with a build that succeeded; the reason bounded and on one line; an unknown result is nothing known; which class a run ran |
| `ObjectiveEvidenceTest` base cases (3) | A run on the base never decides a criterion, pass or fail; it is logged by id and result and is a run of its own; the base is taken once, never moved by a later turn or a revision |
| `ObjectiveStoreTest` base cases (2) | The base and a run on it survive a restart, names out of the log; an O4 build reads that run as reported and meets nothing by it |
| `AdeFailBeforeTest` (6) | Real Git, a build that only looks: the scratch holds the base's code (not HEAD's, when the fix is committed since), the test's file as it is now and the other tests as the base had them; an assertion failure, a compile error, a project below the repository's top; refusals (no base, no such test, two of that name, a base gone, no Maven or Gradle); the folder, its index, worktrees and stash untouched and no scratch left, even when the build throws |
| `AdeObjectiveFailBeforeFxTest` (1) | O5 end to end with the fake agent in a real repository: the turn carrying the first brief keeps the files before it (an uncommitted edit too) as the base, under its ref; a later turn does not move it; Check it fails before on the card runs the class on the base (old code, new test), records the assertion failure and shows it; the criterion stays unverified |
| `PlanMatcherTest` (9) | O6 matching: the first plan numbered in order; the same text (case, full stop) and a reordering keep ids; a rewording keeps its id and an unlike step at its place does not; the place tips a likeness just short of the line; a dropped step keeps its id, it is never given again and comes back with it; an id the step says wins, an unknown one is ignored; dependencies by place become ids, a list with none keeps those it had, less the dropped; the oldest dropped go past the cap; a circle of dependencies is seen |
| `ObjectivePlanTest` (7) | O6 rules: the first list is revision 1 and a status alone revises nothing; a rewording is a revision, not a change of scope, and the log holds no step text; dropping a step not done or growing by more than half changes the scope, the next part once all is done does not; the agent's list never replaces the tool's plan, which keeps its dependencies and checks; the tool's plan checked whole (empty, too many, blank, unknown criterion, bad dependency, a circle) while a long list is cut; a step naming a criterion is done only when it is met; a criterion revised away is dropped from its steps |
| `ObjectiveStoreTest` plan cases (2) | The plan survives a restart with its ids, dependencies, checks and last change, and a rewording after keeps them; the next id after a restart is a new one; an unreadable plan is dropped, its objective kept |
| `ObjectiveBriefTest` plan case (1) | The brief lists the plan by ids with what each waits for and checks, through the redaction, and names the tool hedged |
| `McpChatsTest` plan case (1 more, 1 changed) | `objective_plan` is offered only with objectives on, takes `steps`; one line each, pending by default, a bare text a step; refuses no steps, a step with no text, a bad status, a `dependsOn` that is not a list, more than 30; a bad call never reaches the window |
| `AdeObjectivePlanFxTest` (1) | O6 end to end with the fake agent's plan lists: kept as the plan, the card's heading and rows; a rewording keeps the id; a step not done dropped is said, shown in amber and logged `scope`; the log holds ids only; `objective_plan` through the chat's tools sets dependencies and a check, its step shown as done by its word until c1 is met (for a screen reader too), an unknown criterion refused with what to fix, and the agent's list after changes nothing |
| `ObjectiveAttentionTest` (4) | O7 order and notices: a decision, then a pause, then review, then work, then ended, the latest changed first; every group counted; a search matches each word in the outcome, criteria, id, project or branch; a new decision and ready for review are told once (not again when another change keeps it ready), nothing an objective waited on before the window saw it, ready again after more work told again, nothing once ended |
| `AdeObjectiveNoticesFxTest` (1) | O7 with two windows over one store: only the window whose agent runs the objective tells of it, each thing once, though both hear every change |
| `AdeMissionControlFxTest` (1) | O7 end to end with the fake agent: ready for review posts the objective's notification and not the turn's own; a decision posts one with the question; Mission Control over a session, the keyboard in its search, counts, A (decision) before B (review), no percentage, search, no match, filter, dense; Esc puts the session back; ↓ and Enter open A with its card open and the keyboard on it; Changes, Tests (by command) and Overview show and close the panes; the jump palette lists the objectives first and opens one; the decision's notification opens A on its recommended option, the review's opens B on Accept; nothing told twice; with Needs you off in Settings a decision posts nothing; a folder that is no project is named by its own name, not its path |
| `ReviewGroupTest` (6) | O8 groups: by step, whole files of every turn on it, a turn on two steps in both, the rest apart, a step with no file no group; by criterion through the steps that check it, the rest what none checks; Accept is metadata (state and plan unmoved), a changed file or one that joined makes it to review again, a file not read yet counts as unchanged; a revision kept with its note, revised once its files change, replaced by a later word; a turn kept only with files, once, the oldest past 100 dropped; a bad key refused; the steps a turn worked on |
| `ObjectiveStoreTest` review case (1) | Turns and marks survive a restart, the note and file names kept out of the log; an unreadable turn or mark dropped alone |
| `AdeObjectiveReviewFxTest` (1) | O8 end to end in a real repository, the fake agent writing files on disk past Editora: each turn kept with what its checkpoints saw and the steps it worked on (the plan taken as the turn began); the card's groups and files; Accept leaves the files, index and status as they were, and the keyboard stays on the group; a file edited by hand makes the group changed when the card opens; Request Revision records the note and sends it as the next prompt, and the agent's revision makes the group revised; a file opens the Diff pane; by criterion |
| `RecipeTest` (7) | O9: a recipe read with its stages, checks, sign-offs and cap; a field it does not know (permissions, mode, tools, commands, env, MCP servers), at the top or in a stage, refuses the whole file; a wrong file says what is wrong; the autonomy capped, never raised, for every pair; the fingerprint of the text, line ends aside; an objective made with one gets its criteria numbered on, a test check with its class, the sign-off, the constraints joined, the autonomy capped, the stages kept, and the brief its stages; a stage met once its criteria are; an edit keeps the recipe |
| `RecipeLoaderTest` (4) | A project's recipes by name, each with its recipe or why not (a permission field, too big, not UTF-8, a link out of the project); at most 50; untrusted never used, trusted asked until this very file is approved, and again once changed; approvals kept per project and read after a restart, an unreadable file approving nothing |
| `ObjectiveStoreTest` recipe case (1) | The recipe survives a restart; a stage that cannot be read is dropped alone, the criteria kept |
| `RoleBudgetTest` (6) | O10: a role adds a run once, never the lead's or a known one, at most four, not once ended; limits clamped, the first spent named, turns before minutes before cost; each run's reported cost added up, a fresh count all new, no number nothing; spending is said once, pauses a working objective, a run still listed working and a stop keep the budget's reason, a raise keeps it paused until a prompt; a limit already spent when set is said once and pauses a working objective; the brief tells a role its role after the whole brief, the lead its roles and budget |
| `ObjectiveStoreTest` roles case (1) | Roles and the budget survive a restart, costs per run; a role of an unknown kind is dropped, its run kept |
| `AdeObjectiveRolesFxTest` (1) | O10 end to end with the fake agent: Add Role starts a tester in the lead's mode and a reviewer, with another model, in Plan mode, each a side session of the lead told its role with the brief; both kept as runs and listed on the card, a model by its name; each turn reaches the lead as a note; a spent turn budget holds the lead's prompt in the composer and disables Add Role, the card saying so; raised with a minute limit, a running turn past it is stopped and said, the objective paused for its budget with the time counted; a reported cost spends a cost limit |
| `EvidenceKindsTest` (10) | C4 rules: each kind meets only its own criterion; a module's build not the folder's; new problems apart from old ones, an unfinished check not met; a file by its path; one method whatever else failed, a large run keeping the methods named and failed; an analysis or file with no name refused; evidence a criterion rests on not pushed out; kinds, methods and issues survive a restart; the output bounded, owner-only, out of the index, gone with its evidence |
| `BuildTaskKindTest` (5) | C4: builds told from analyses and from the rest, for each tool; a run that cannot fail says nothing; the output's tail bounded |
| `AdeCheckRunnerTest` (11) | C4 with real Git, a build that only answers and fake servers: exit code, files and output kept; files changed meanwhile said; refusals; a stop, or a tool that does not start, gives no evidence; new problems the change's own; a silent server fails the check; changed lines read whatever their text, below the top too; a file missing, older or fresh |
| `AdeObjectiveEvidenceFxTest` C4 cases (5) | A long name cut on the menu, whole in its tooltip; a build there is evidence for every objective of the folder, a file only for the one that asked; one method meets its criterion; an IDE window's build is evidence, a module's or a stopped one not; Run Check, its Stop, its result and its output |
| `BuildCoordinatorFxTest`, `TestRunCoordinatorExitCodeFxTest`, `AdeFailBeforeTest`, `RecipeTest`, `ObjectiveBriefTest` C4 cases (1 each) | An IDE build and test run told with their end, a clean or stopped one not; one method run on the base; the recipe's new kinds and fields; the brief's words for them |
| `AdeObjectiveViewsFxTest` (2) | C1 end to end in a real repository: each of the four views, chosen on the card's bar, shows its pane with the objective's part at its top naming the objective; the Plan view lists the steps, Tests the criteria, Activity the events newest first; the Changes header counts 2 files and +2 −1 since the base (a new untracked file counted), the group the same; the card holds no criterion, step, review, event or evidence, and one status line; a session with no objective shows no part; the open card, Mission Control's filter and its dense list written to `view.json` and read back by a new window |
| `ObjectiveLifecycleTest` (7) | C2: a draft has no run, is edited as a draft, refuses Accept and Pause, and Start gives it its lead once (STARTED); planning while a gated lead is in plan mode and while its plan waits, then running, never for autonomous; Pause is pausing, run activity ignored, paused when the turn ends, stopped or failed; done runs verify while a test runs or a test criterion is stale, a manual one never; Integrate refuses unmet unless overridden, integrating until Integrated (completed, unmet recorded) or back to review; the reconciler's planning, plan-waits and tests-running; a draft stored, read back with no run and started through the store |
| `ObjectiveGlanceTest` (9) | C3: suggestions stripped, a criterion, blank or repeat skipped, added as the next manual criterion (a revision, SUGGESTION_ADDED then REVISED), dropped, taken off by an edit that types one in, capped at 8 and refused past it, cut at 300, refused once ended; Accept says *accepted* or *accepted unmet*, Integrated *committed* or *pull request opened*, each with its unmet variant; a spec's budget limits on the objective and the draft from the start (BUDGET_SET after CREATED, nothing spent); the files changed, each once, sorted; suggestions stored, schema 9, none from an older index; the brief lists them and says how to suggest; a transcript's context share (none said, no size, never past full); the starter recipe written, never over a file, and read as a recipe |
| `AdeObjectiveGlanceFxTest` (4) | C3 end to end with the fake agent: the card's glance names the lead's branch, counts the file a turn wrote, and says the context share the agent reported (90%); the lead's `suggest_criteria` puts two on the card (a repeat skipped, nothing new the second time), Add makes one criterion c1 (revision +1) that the next brief carries, Drop forgets the other; the composer's Recipe chip shows with no recipe, its create row writes `feature.json` and lists it, the Budget chip sets 20 turns and $5 that the started objective has (BUDGET_SET), the next starting with none; Mission Control's row counts a file and quotes the waiting decision cut short, and another says *Completed · pull request opened · Pull request #12*, and at 900 pixels the list never scrolls sideways; with no IDE window open and a new window's session read on a thread, the starter still opens in an IDE tab |
| `AdeObjectiveLifecycleFxTest` (4) | C2 end to end with the fake agent: Pause on the card and Stop on the session are pausing until the hanging turn ends, then paused, and Resume asks the lead to go on (running, then ready for review); Save as Draft stores a draft with no session, Mission Control's open fills the start screen and Send starts that draft with its brief; Accept and Commit integrating, back to review when the commit dialog is cancelled, completed when the commit is made (a commit in the worktree), and a pull request on the session completes Accept and Open PR; **two objectives run at once in two worktrees** (both running together, one ending while the other runs, each review holding only its own file, the project untouched) |
| `ObjectiveViewStateTest` (3) | C1: nothing kept is the defaults; what is kept is read back by a new instance; an unreadable file is the defaults, a blank filter All, only text ids kept |
| `AdeObjectiveRecipeFxTest` (1) | O9 end to end: an untrusted folder offers no recipe; trusted, the good one offered and the one naming a permission refused with why; the first use shows every word and asks once, then is used with no question; the autonomy picked is capped and the higher rows say why; the approval kept; a changed file drops the choice and asks again, declined chooses none, the text approved again asks nothing; the objective gets the criteria, constraints, capped autonomy and recipe, the agent's first prompt the stages, the card its stage lines |
| `AdeClassesNotLoadedTest` | `com.editora.objective` and `ui.AdeObjective*` not loaded on an IDE-only launch |
| `StoreShapeGuardTest` | The index shape's pin |
| `PlanEditsTest` (12) | C5 rules: each change a revision of the developer's, logged by ids and told once; refusals with their reason; a cancelled step's waiters wait for what it waited for; a list sent without knowing undoes nothing, and what the lead says once told counts; the tool refused until told, and for a cancelled step; owners by name; the note's words, secrets out; checkpoints kept and dropped; an expected failure told from one that is not |
| `PlanGraphTest` (3) | C5: a plan that forks and joins as rows; a step under the last it waits for and near those above it; a circle read from disk is cut |
| `AdeObjectivePlanEditsFxTest` (1) | C5 end to end with the fake agent in a Git folder: added, moved and cancelled from the menu, what is typed and the keyboard kept as the plan changes under it; Tell the Lead says all of it in one prompt; `objective_plan` refused with what changed, then taken; a completed step keeps its turn, shown in the Diff pane; the graph's boxes, arrows and menus; the log |
| `AdeObjectiveRolesFxTest` second case, `ObjectiveStoreTest` C5 case | A role's own list and tool never change the lead's plan (failed before the fix); owners, marks, checkpoints and untold changes survive a restart |
| `DecisionRulesTest` (10) | C6 rules: a limit pauses and approves nothing, also one that passes in a turn; the last to expire pauses; asked again, the same decision; kept blocked holds, go on lets go, not back; only the named steps blocked until answered; only a decision made is recorded, after the end too; the inbox's order; one asked again is told again |
| `DecisionRecordTest` (5) | C6: the first in `docs/adr`, the next numbered after it, never over a file; the project's own folder and its numbers' width; no writing through a link out of the project; what a record says, secrets out; file names |
| `ObjectiveStoreTest`, `McpChatsTest` C6 cases (1 each) | The new fields survive a restart; the new arguments read, and a bad one refused before it reaches the window |
| `AdeDecisionInboxFxTest` (6) | C6 end to end with the fake agent: *Needs you* lists two objectives' decisions in order, the keyboard through them, one answered there with its words kept through a refresh; kept blocked prompts nobody, a limit that passes is said (with the session closed too) and approves nothing, Resume does not go past it; an answer being typed stays when another is asked or the limit passes; answered for a closed session, Mission Control stays; a change of the covered session puts neither Mission Control nor the start screen away; a decision saved as an ADR from Activity, its link shown in Files |
| `AdeHunkOriginsTest` (6) | C7: each hunk the turns that wrote its lines, wherever they moved; written over, or taken away after, both's; changed while no turn ran, nobody's; turns at once share only what changed while both ran; new, deleted and taken back |
| `AdeReviewHunksTest` (6) | C7 on a real repository's trees, the project in a folder of it: a group has its turns' hunks, not the whole file; a shared hunk whole in both; a new name links hunks across files; binary, outside the folder and unknown turns said, never hidden; a review's event names its group |
| `AdeHunkInspectorTest` (6) | C7: the lines' problems and the users of what they declare, itself left out; no server, not finished and not said each told apart; stopped, nothing; many references counted |
| `ReviewGroupTest` (2), `PlanMatcherTest`, `ObjectiveStoreTest` C7 cases | By intent and by agent, the rest, the keys; intent and why kept until others are given; they and the turns' trees survive a restart |
| `RoleOwnershipTest` (10) | C8 rules: patterns name a file, a folder or part of a name and nothing else; steps given out all or none, by the coordinator alone, the lead told who did it; files outside a role's steps named until allowed, none guessed at in a shared folder; a role's turns reviewed and its test runs counted once merged; a report a turn, the oldest going first; what each role is told |
| `AdeRoleTreesTest` (6) | C8 on real repositories: a role starts from uncommitted files; a merge lands uncommitted with the index, branch and commits as they were; a conflict writes nothing and is resolved in the role's worktree; a file either side changes meanwhile is never lost; one ref a role |
| `AdeObjectiveRolesFxTest` C8 case (1) | C8 end to end with the fake agent in a Git project: a tester in its own worktree, the coordinator held in Plan mode giving it a step it begins, a file outside its steps named and allowed, the merge, the lead told, the reports |
| `RecipeOrderTest` (10) | C9 rules: a stage opens by its gates, by a test seen failing, or by its steps; latched, moved by the developer; a plan out of order refused; limits add up and never widen; protected files; what the agent is told |
| `AdeObjectiveStagesFxTest` (1) | C9 end to end with the fake agent in a Git project: asked once for each file; an edit refused by MCP and by a write through Editora; a plan approved says the sign-off it lacks and links to it; a change made anyway logged; a stage's file found; the stage signed off, told, sent back; a tester by its file held to its tools |
| `ObjectiveContextTest` (8) | C11 model: a path kept as one under the folder, others refused; pinned or left out, not both; the rules never left out, nor with their folder; a pinned file in a folder left out; the limits; an ended objective; told once and in every brief; what a read is refused with; schema 17 read back, bad paths dropped; a fork takes them |
| `HandoverTest` (15) | C12 model: taken over while turns run and while none does; ready once they have ended; runs, decisions and budgets leave it paused; given back with files, without, and unknown; who is told, once; ended by Accept or Cancel; the round trip through the store |
| `AdeTakeOverFxTest` (4) | C12 end to end with the fake agent in a Git project: a hanging turn taken over, edits and commands refused, prompts held, the IDE window with the strip, the changes shown, Resume telling the agent; through a restart with Hybrid opening the ADE; the switch leaving turn, tabs and objective alone; no switch with objectives off |
| `CoordinationTest` (10) | C13 model: which files two objectives or runs share, changed and planned, and what is not compared; attempts scored by evidence; the hand-off, who leads after it and what the next lead is told, the files changed by hand included; the list of artifacts |
| `AdeCoordinationFxTest` (3) | C13 end to end with the fake agent in a Git project: a lead handed off in the same folder; another attempt in its own worktree, compared, one kept; the files two objectives changed, on the cards, in Mission Control and told once; the artifacts; Explain asked of the lead; a review's title in a narrow pane |
| `ObjectiveMetricsTest` (8) | C14 model: interruptions as decisions and other questions; time to first review, from a draft's start; time in review added up and open until now; revisions asked; criteria met the first time, stale ignored; what it spent; the baseline's medians, review times over the reviewed only, criteria added up; no baseline with none ended |
| `AdeMetricsFxTest` (1) | C14 end to end with the fake agent: Mission Control's Metrics switch shows each row's metrics in place of its detail and the usual of the one ended objective; Dense in a narrow window keeps the outcome whole; off, the detail is back; the Activity view's *Measured* line |
| `AdeObjectiveMetricsTest` (2) | C14: times in minutes, hours or days; each metric on the line, never a percentage; no baseline in its own words |
| `AdeChatLogsTest` (1) | What a closed session's agent said last, from its log |
| `GitIndexCopyTest` (4) | A file changed to one as long in the second of the index: read as it is by the timeline, evidence, a turn's checkpoint and its baseline |
| `ContextTrailTest` (6) | C11: each file once with the turns that read, asked about or changed it, the last named first; failed calls, searches, commands and the folder itself left out; a file elsewhere; what came before the last compaction said and not counted; a rewound turn's changes gone |
| `AdeContextFilesTest` (3) | C11: size, not there, no text, a folder; secrets counted and not kept, a placeholder not counted; the rule files there |
| `AgentLimitsTest` (2) | C11: a limit on tools refuses no read; the `Read` hook registered only where objectives are on |
| `AdeObjectiveContextFxTest` (3) | C11 end to end with the fake agent: the files read with a secret counted and not shown, cost, rules, estimate; pinned and left out from the view; told once with the next prompt; the read refused; the two commands on the tree's selection, a folder, and what they refuse; a closed session’s view claims nothing of its transcript until it opens |
| `ClaudeCodeAgentTest`, `EditoraAgentTest`, `McpChatsTest` C11 cases | A left-out file refused to the agent's own read tool with the reason, another file read |
| `TimelineTest` (11) | C10 model: events and points in order under their steps, a turn's point once; points with no log; steps reopened by a restore and done again by going back, still the same turn's work, also for a step never seen in progress; a point that has the work an earlier restore took out; a role's work from its merge; told once; 20 restores kept, no id twice; what a fork takes and leaves; schema 16 read back, an ended objective forked |
| `AdeTimelineTreesTest` (6) | C10 in real repositories: files put back and back again after a `git gc`, index, HEAD, stash and ignored files left; only the session's folder below the top; no commit yet; a tree no longer kept; a file written meanwhile stops it with nothing written; old kept refs dropped |
| `AdeObjectiveTimelineFxTest` (1) | C10 end to end with the fake agent in a real repository: a point compared with the files now and with the next turn; the question naming every file, No changing nothing; put back, the step reopened, the lead told once; back again; a fork in its own worktree with the point's files, its brief and base, the link to it; refused with the reason while a session works |
| `ClaudeStreamTest`, `ClaudeCodeAgentTest`, `EditoraAgentTest` C9 cases | The hook asked for and answered from a scripted CLI; a refused tool neither offered to the model nor run |
| `ObjectiveStoreTest`, `McpChatsTest` C8 cases (2) | All of it survives a restart, names out of the log, a report's text gone with it; `objective_assign`, `files` and `report`, each wrong call refused before the window |
| `AdeObjectiveReviewFxTest` C7 cases (2) | A file opened in the IDE is in its project's window, at its line, also when that window opens with it; C7 end to end with the fake agent: by intent of itself, *Why*, a group unfolded with the keyboard kept, its own hunk only, what it hangs together with, Inspect with a server that says what it is given, a hunk opened in the IDE, a note being typed kept as a file changes, a change by hand shown as nobody's, what the agent is told; by agent |

O9 checked by hand on Linux (Xvfb, scratch config, the fake agent, a trusted project in Git with two recipes): the
composer's Recipe chip listed *Bug fix (bugfix.json)* and, unavailable, `wide.json`, which names a permission; choosing
Bug fix showed every stage, check, sign-off, the constraints and *Autonomy: at most Collaborative*, and Use Recipe
chose it; the objective started with it had c2 *By ParserTest*, c3 and c4 by hand after the developer's c1, *Keep the
public API* in its constraints, and the card's *Recipe Bug fix · stages met: 0 of 2*; ticking c3 and c4 marked stage 3
✓; the agent's first prompt carried the stages; the approval was in `objectives/recipes.json`. After the file was
changed, opening the chip dropped the choice and choosing it again asked, saying it changed; Cancel chose none. After a
restart the card showed the recipe as before.

O10 checked by hand on Linux (Xvfb, scratch config, the fake agent's plan scenario, a project in Git, the lead in a new
worktree): an autonomous objective's card offered **Add Role** and **Budget…**; Add Role ▸ Tester listed *Lead’s model
(Model One)*, *Model Two* and *Broken*. The tester started as a side session of the lead in the lead's worktree and
mode (Ask), its prompt the brief and its role; its turn reached the lead as a note and woke it. The reviewer, on Model
Two, started in Plan mode, the status line saying so. The card listed both roles as links; one opened the reviewer's
run. Budget… with *x* in Turns kept OK disabled; 3 turns, with 5 spent, showed *Budget spent (turns): 5 of 3 turns* in
amber and disabled Add Role; a prompt to the lead stayed in the composer, the status line saying why. Raised to 20, the
same prompt went. After a restart the card showed the budget (6 of 20) and both roles; the index was schema 8. No
exception in either log. The minute and cost stops were not checked by hand (the FX test covers both). Setting a limit
already spent showed the line but recorded no *Budget spent* event: fixed, with a test (above).

O8 checked by hand on Linux (Xvfb, scratch config, the fake agent writing files on disk, a project in Git): an
objective's first turn wrote two files past Editora and its card's Review showed one group, s1 with both; Accept said
*Group accepted. No file was changed*, left `git status` and the index as they were, and the keyboard on Request
Revision; a file link opened the Diff pane on Uncommitted with both files; Request Revision… from the keyboard sent the
note as the next prompt, the agent's revision rewrote the file, s1 then said *Revised: review again* and the new turn
went to s2, the step it worked on; after a restart all of it was there. Found by hand and fixed, each with its test:
a narrow card cut the review's labels and buttons (now they keep their width, the title wraps); an opened card taller
than the window pushed the window past the screen (its details now scroll past 45 % of the window's height). Found by
the FX test and fixed: the plan a turn began with was taken when the transcript's Busy was heard, which the log can
hand on after a quick turn ended; it is now taken as the turn begins.

O7 checked by hand on Linux (Xvfb, scratch config, the fake agent, a project in Git): two objectives made from the
start screen, the workspace bar on the card (Plan 1/3 with the plan's count); Session: Mission Control from Ctrl+K
covers the session with its Back link and the keyboard in the search; counts, both rows Ready for review with the plan
and criteria counts and no percentage; a click on a row opened its session with the card open, Changes opened the
Diff pane beside it; after a restart both were listed again; "retry steps" left one row, Dense put each on one line,
Esc went back to the session it covered; no exception in either log. Found by hand and fixed, with its test: a folder
that is no project showed its sidebar heading, the whole path, where its name belongs.

O6 checked by hand on Linux (Xvfb, scratch config, the fake agent's `#steps[...]` plan lists, a project in Git): an
objective started from the start screen with its first list became revision 1 with s1–s3 on the card (✓, ▸, ○); a
reworded *Add retries to the payment client* kept s2 (revision 2); a list without *Write the docs*, not done, was
revision 3, said in the status line and shown in amber as *0 added, 1 dropped*; after a restart the card read the same
from the index and the transcript's replay changed nothing; a list after it brought *Write the docs* back as s3 and
gave *Tell support* s4, not a change of scope (every step had been done). No exceptions in either log.

O5 checked by hand on Linux (Xvfb, scratch config, the fake agent, a Maven project in Git with real `mvn test`
offline): an objective from the composer with an uncommitted edit in the folder; its first turn logged *Code before
kept: files 0f33b9e*, the same tree `git write-tree` gives through a copy of the index with that edit, and the ref
`refs/editora/objectives/<id>/base` names it. The menu offers *Check it fails before* only once c1 is checked by a test
class. A change (negatives clamp to 0) and a test asserting it: the run on the base showed *Fails before, on an
assertion (AssertionFailedError)* (Maven: 1 passed, 1 failed, exit 1), the criterion still *Not checked yet*. A test
calling a method only the change adds: *Does not compile against the code before* in amber, the first run marked
stale as the files moved. The folder's status and worktree list unchanged, no scratch left in the temp folder; after a
restart the base, both runs and the row were there.

O4 checked by hand on Linux (Xvfb, scratch config, the fake agent, a two-test Maven project with real `mvn test`
offline): an objective from the composer; c1 set to *Checked by every test of the folder* (Not checked yet); Run Tests
in the Run pane: Met at the files the run saw, the tree checked by hand against `git write-tree` through a copy of
the index, the repository's status untouched; the parser edited, then Accept: the run went stale first and the
confirm asked with 2 of 2 unmet; the parser broken and Run Tests again: Not met, one failed test; a quit and a
relaunch: both runs and Not met read back. One thing found there, fixed with a regression test: a ticked criterion's
menu followed its text and sat below its line, while a test criterion's sat at the right edge.

O3 checked by hand on Linux (Xvfb, scratch config with the MCP server on, the fake agent): an objective started from
the composer; the agent's own relay command and chat token (from its MCP configuration) called `objective_get` and
`request_decision` through the real relay, as Claude Code would; the card showed the decision (recommended option
tagged, state *Waiting for you · a decision waits for you*, a line in the transcript); choosing the option recorded
it and sent it to the agent, which echoed it; a second decision, then a quit and a relaunch: still waiting, shown on
the closed session's card; answering it resumed the session and sent the answer. Two things found there, fixed with
a regression assertion each: the transcript line put a stop after the question's own mark, and Accept stayed enabled
though it is refused while a decision waits.

O2 checked by hand on Linux (Xvfb, scratch config, the fake agent's plan scenario, Ask picked): the Objective chip,
criteria, constraints and Plan only; the session started in Plan mode with the brief; no waiting plan after the turn;
picking Code refused on the status line; the agent's own switch to Code put back with its line; "Ready to code?"
answered keep planning, its plan shown as written.

O1 checked by hand on Linux (Xvfb, scratch config, fake agent): make, brief and its line, Running → Ready for review,
restart showing the card on the read-only view, Edit to revision 2 with the new brief, marking a criterion, Accept
with criteria unmet through the confirm.

## Size

**C14:** about 420 lines of production Java (+133 −7, and 291 in two new classes), 20 new strings in each of 11
catalogs, 1 CSS rule, about 460 lines of tests. No hot path touched: the logs are read off the JavaFX thread, only when
Metrics is turned on or an objective changed while it shows; the Activity line uses the log the timeline already reads.
With the switch off none of it is made, and an IDE-only launch loads no ADE class.

**C13:** about 2,020 lines of production Java (+722 −90, and 1,300 in six new classes), 68 new strings in each of 11
catalogs, 10 CSS rules, about 800 lines of tests. No hot path touched: the radar compares again only when an open
objective changed, from what the store has in memory; the attempts and artifacts are filled only while their pane shows
them; a log is read off the JavaFX thread, and only on a hand-off. With the switch off none of it is made, and an
IDE-only launch loads no ADE class.

**C12:** about 1,730 lines of production Java (+693 −48, and 1,037 in six new classes or records), 48 new strings in
each of 11 catalogs, 14 CSS rules, about 815 lines of tests. No hot path touched: the strips follow the objectives when
one changes, not the typing or the agent's text; a refused tool costs one look in a set in memory; Git runs off the
JavaFX thread, and only on Take Over, Show My Changes and Resume. A copied index makes Git read again the few files of
the index's own second. With the switch off the windows have no perspectives, and an IDE-only launch loads no ADE class.

**C11:** about 1,650 lines of production Java (+526 −166, and 1,125 in five new classes), 56 new strings in each of 11
catalogs, 6 CSS rules, about 925 lines of tests. No hot path touched: the view is filled only while the Files pane
shows it, and only when a turn begins or ends, the agent reports its use, or the objective changes; the files are read
off the JavaFX thread. With objectives switched on, Claude Code (CLI) asks Editora before each `Read`, one message each
way and a check in memory; with the switch off that hook is not there.

**C10:** about 1,970 lines of production Java (+771 −93, and 1,197 in five new classes or records), 51 new strings in
each of 11 catalogs (2 removed), 8 CSS rules, about 940 lines of tests. No hot path touched: the timeline is made only
while the Activity view shows, from the event log it read already; Git runs off the JavaFX thread and only on Compare,
Restore and Fork; a prompt costs one more look at the objective in memory. With the switch off none of it is there, but
for the Diff pane's row for a commit's name.

**C9:** about 2,710 lines of production Java (+1,992 −292, and 715 in seven new classes or records), 49 new strings in
each of 11 catalogs (2 reworded), 4 CSS rules, about 990 lines of tests. No hot path touched: an agent's tool call costs
one check in memory, and a turn's end compares the files it changed; nothing runs on typing or scrolling. With the
switch off no run is held. One thing is there for every Claude Code (CLI) session, also with the switch off: its new hook
asks Editora before each web, PowerShell, Monitor and MCP call, one message each way.

**C8:** about 2,430 lines of production Java (+1,674 −208, and 755 in five new classes), 46 new strings in each of 11
catalogs (1 reworded), 4 CSS rules, about 850 lines of tests. No hot path touched: Git runs off the JavaFX thread and
only as a role starts, merges or is given a step; a role's turn end costs one more write to the index.

**C7:** about 1,990 lines of production Java (+844 −131, and 1,150 in four new classes), 44 strings in each of 11
catalogs, about 15 CSS rules, about 860 lines of tests. No hot path touched: the trees are read off the JavaFX thread and only
once a group is unfolded; a language server is asked only on *Inspect*.

**C6:** about 1,440 lines of production Java (+942 −95, and 493 in two new classes), 31 new strings in each of 11
catalogs (2 reworded), about 1,070 lines of tests. No hot path touched: the limit is watched by one sleeping task, only
while a decision has one; the decision list is filled only while Mission Control shows; a change in the session list
costs one more comparison for the selected row.

**C5:** about 1,840 lines of production Java (+1,840 −155, five new classes, much of it Javadoc), 43 strings in
each of 11 catalogs, about 980 lines of tests. No hot path touched: the plan is read when the agent sends its list
or the developer changes it, and the view is filled only while the Plan pane shows it; a turn's end that completed a
step waits, on the virtual thread O4 already uses, for the tree the turn's own checkpoint took.

**C4:** about 1,410 lines of production Java changed (+1,407 −207) and 1,020 in seven new classes, 70 strings in each of
11 catalogs (1 removed, 7 reworded), 5 CSS rules, about 1,000 lines of tests. Hot path: with nobody listening a build's or
test run's output line costs one null check. With an objective open on the folder, each line is added to a bounded
tail. Nothing runs on typing, rendering or the transcript's stream.

**C3:** about 860 lines of production Java changed (+855 −44), a 14-line starter recipe, 15 lines of CSS, 27 strings in each of 11
catalogs (one removed: Mission Control's decision count), about 715 lines of tests. No hot path: the glance reads the
lead's last context use and the review's files when the card is shown; Mission Control's rows the same per row, no Git
call.

**C2:** about 860 lines of production Java changed (+860 −54, much of it Javadoc), 30 strings in each of 11 catalogs,
about 745 lines of tests. No hot path: with the switch off nothing of it loads. With it on, a turn's start and end and a mode change
each run one reconcile (a few map lookups per open objective; an unchanged command writes nothing), and the evidence
recorder notes a run's start and end on its own thread.

**O10:** about 990 lines of production Java (+991 −30, much of it Javadoc; 190 in the two new records), 48 strings in
each of 11 catalogs, 3 CSS rules, 610 lines of tests. With the switch off nothing of it loads; the only shared change
is that `TranscriptEvent.Usage` carries the reported cost beside its text. With it on: one store write per turn end of
an objective's run (its turn counted) and one per usage report that carries a cost; a side session's start asks one
hook; a prompt asks one hook whether it waits; a `PauseTransition` runs only while a turn of an objective with a minute
limit runs. Turns are now heard from the lifecycle's own hooks, not the transcript, so nothing new runs per event.

**O9:** about 410 lines of production Java changed (+408 −19, much of it Javadoc) and 770 in five new classes, 40
strings in each of 11 catalogs, 3 CSS rules, 710 lines of tests. No hot path touched: with the switch off nothing of it
loads. With it on, the composer reads `.editora/workflows/` (at most 50 files of 64 KB) on a virtual thread when it is
switched on, its project changes, the chip opens, or a session starts; an objective's card draws a line a stage.

**O8:** about 530 lines of production Java (+532 −7, much of it Javadoc) and 730 in five new classes, 30 strings in
each of 11 catalogs, 10 CSS rules, 620 lines of tests. No hot path touched: with the switch off nothing of it loads.
With it on, a turn's end costs a hook call; for a turn of an open objective, the files its checkpoints differ by are
read on a virtual thread (`git diff-tree` of two trees already written) and one index write follows. The card reads
the review's files' fingerprints on a virtual thread when its review changes or it is opened.

**O7:** about 1,130 lines of production Java (+1,132 −13, much of it Javadoc), 12 command titles and 36 strings in each
of 11 catalogs, 15 CSS rules, 675 lines of new tests. No hot path touched: with the switch off nothing of it loads.
With it on, each store change a window hears is compared with the one before (the open objectives, a few dozen at
most) for new decisions and new reviews; Mission Control is built the first time it is opened and refreshed only on a
store change while it is open; the jump palette adds the open objectives' rows when it opens.

**O6:** see the commit; no hot path touched: with the switch off nothing of it loads. With it on, each plan update a
chat sends while its objective is open is matched (a few dozen short strings) and written to the index on the
store's thread; the card fills its plan only when the plan or the criteria change.

**O5:** about 1,040 lines of production Java (+1,044 −13, much of it Javadoc), 27 strings in each of 11 catalogs,
two CSS rules, 950 lines of tests. No hot path touched: with the switch off nothing of it loads. With it on, a turn
start costs one more hook call, and an objective's first turn one `git update-ref` on a virtual thread; the run on
the base happens only when asked, on a virtual thread, in a scratch worktree.

**O4:** about 1,570 lines of production Java (+1,569 −27, much of it Javadoc), 31 strings in each of 11 catalogs,
nine CSS rules, 1,030 lines of tests. No hot path touched (typing, rendering, the transcript's stream): with the
switch off nothing of it loads. With it on, the recorder holds a lease on the services of each folder an open
objective works in (nothing is built until a part is used) and runs `git add -A` and `git write-tree` on a virtual
thread at a test run's start and end, a turn's end, opening the card and Accept; the turn's tool calls are read as
they finish and let go.

**O3:** about 1,050 lines of production Java (+1,048 −11, much of it Javadoc), 26 strings in each of 11 catalogs,
four CSS rules, 740 lines of tests. No hot path touched: the tools run only when an agent calls them, and the card
fills its decisions only when they change.

**O2:** about 750 lines of production Java (+748 −63, much of it Javadoc), 23 strings in each of 11 catalogs, two
CSS rules, 475 lines of tests (the composer FX test, domain cases, a `#modeto` step in the fake agent). No hot path
touched: the plan lock is one supplier call where a mode changes or a permission is asked, and none per token.

**O1:**
About 2,270 lines of production Java (half of it Javadoc and comments), 65 strings in each of 11 catalogs, 1,030
lines of tests. No hot path touched: the reconciler runs on catalog listings, already handed to the FX thread once per
change; the send path gains one map lookup.
