# Objectives in the ADE: as built (O1, O2)

Status: **experiment on `exp/ade-objectives`: O1 built 2026-12-16, O2 2026-12-17; pushed for review, not merged.**
Plan and reasoning:
[gap-analysis.md](gap-analysis.md) (sections 7 and 8). Where the two differ, this page says what was built and why.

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

## Not built in O1 (from the plan)

- The **side pane**. `AdeWindowState.PANES` is a static list read by menus, commands, keymaps and saved state; a
  pane that exists only with the switch on would leak into switch-off behaviour. The card replaces it.
- The **row mark** in the session list.
- Command ids (replaced by idempotency by effect, above). DRAFT (Make goes straight to READY).
- Evidence, verification, MCP tools, Mission Control, roles: later steps (gap-analysis.md section 9).

## Tests

| Test | Checks |
| --- | --- |
| `ObjectiveTransitionsTest` (38) | Legal and refused transitions, ended states only by the developer, a run's earlier DONE/FAILED leaves READY, revisions keep criteria by text |
| `ObjectiveReconcilerTest` (5) | Ranking of runs, restart pause, ended objectives left alone |
| `ObjectiveStoreTest` (13) | Restart round trip, seq continues, owner-only, torn line, one open objective per session, corrupt and newer index, chain order and quit wait |
| `ObjectiveBriefTest` (3) | Brief text, redaction, the autonomy line |
| `AdeObjectivesFxTest` (3) | Fake agent end to end: brief once with its line, Running → Ready for review once per turn, criterion on the card, Accept unmet asks and records; restart pauses and resends an unsent brief, card shown over the read-only view; switch off: no objectives, command, menu row or folder |
| `AdeObjectiveComposerFxTest` (4) | O2 with the fake agent's plan scenario: from the start screen the first prompt is the outcome with the brief; plan only starts in Plan mode though Ask was picked, refuses the mode picker, puts back the agent's own switch, answers "Ready to code?" with keep planning and shows its plan; collaborative starts in Plan mode and implements in the mode picked; autonomous starts in the mode picked; plan only is not offered for an agent with no plan mode; switch off: no composer |
| `AdeClassesNotLoadedTest` | `com.editora.objective` and `ui.AdeObjective*` not loaded on an IDE-only launch |
| `StoreShapeGuardTest` | The index shape's pin |

O2 checked by hand on Linux (Xvfb, scratch config, the fake agent's plan scenario, Ask picked): the Objective chip,
criteria, constraints and Plan only; the session started in Plan mode with the brief; no waiting plan after the turn;
picking Code refused on the status line; the agent's own switch to Code put back with its line; "Ready to code?"
answered keep planning, its plan shown as written.

O1 checked by hand on Linux (Xvfb, scratch config, fake agent): make, brief and its line, Running → Ready for review,
restart showing the card on the read-only view, Edit to revision 2 with the new brief, marking a criterion, Accept
with criteria unmet through the confirm.

## Size

**O2:** about 750 lines of production Java (+748 −63, much of it Javadoc), 23 strings in each of 11 catalogs, two
CSS rules, 475 lines of tests (the composer FX test, domain cases, a `#modeto` step in the fake agent). No hot path
touched: the plan lock is one supplier call where a mode changes or a permission is asked, and none per token.

**O1:**
About 2,270 lines of production Java (half of it Javadoc and comments), 65 strings in each of 11 catalogs, 1,030
lines of tests. No hot path touched: the reconciler runs on catalog listings, already handed to the FX thread once per
change; the send path gains one map lookup.
