# Objective-centric ADE: gap analysis, architecture and first slice

Status: **adl took D1–D10 as recommended on 2026-12-16; O1 built the same day, O2–O9 on 2026-12-17, O10 on
2026-12-18; merged to `master` on 2026-12-26 ([#2517](https://github.com/adriandeleon/Editora/pull/2517)), off by default. As
built: [objectives.md](objectives.md), which wins where the two differ.** Written for the branch `exp/ade-objectives`,
cut from `origin/master` at `ff3afb797`, and kept as it was decided then. Input: [BLUEPRINT.md](BLUEPRINT.md) and its mock-ups in [assets/](assets/).

Paths below are under `src/main/java/com/editora/` unless they say otherwise. Line numbers are as of `ff3afb797`.

## 1. Summary

The blueprint describes an **objective-centric** ADE. Editora's ADE is **session-centric**: its unit of work is a
chat (`AgentSession` + `SessionRecord`), modelled on Claude Code Desktop. Since 2026-12-08 it has grown much of what
the blueprint asks for, but at the level of a chat or a turn, not of a durable contract above them.

- **Much of the blueprint exists already, in a session-level form.** Worktree isolation, turn checkpoints, fork,
  rewind, a decisions record, a "Not verified" chip, an outside-the-task check, AI review, per-hunk Keep and Undo,
  the outward gate, side sessions, Auto-fix, the PR pane, the attention model, and IDE + ADE as linked windows over
  one process are all built (sections 3 and 4).
- **The missing piece is one layer, not a rewrite.** That layer is a durable `Objective` that owns:
  - an outcome, acceptance criteria and a policy;
  - one or more sessions (its *runs*);
  - a validated state machine;
  - a sequenced event log;
  - evidence tied to a workspace revision.

  Today none of those exist. Session status is five values with no transition rules (`SessionRecord.java:117`). Plans
  are per-turn and not persisted (`TranscriptLog.java:228`). Evidence is a per-turn regex verdict that is never stored
  (`session/TurnEvidence.java`). Pending questions die on restart (`SessionCatalog.java:808`).
- **Recommendation.** Add the objective as an optional wrapper *over* sessions, in a new pure package
  `com.editora.objective`, behind an experiment switch. Sessions stay first-class: a chat with no objective behaves
  exactly as today. The first slice (section 8) creates an objective from an existing chat, gives it criteria
  and a state that survives restart, and shows it on a card over the session's transcript (planned as a side pane;
  see objectives.md for why it changed). It needs no change to the
  session catalog's schema, the settings schema or the IDE.

## 2. What the blueprint calls things, and what Editora calls them

| Blueprint | Editora today |
| --- | --- |
| `--harness` launch mode | `--ade`. The 2026-12-06 "Harness Mode" proposal became the ADE ([ADR 0023](../../decisions/0023-ade-window-profile.md)) |
| AgentRun | A session: `ui/AgentSession` (live), `session/SessionRecord` (stored) |
| WorkspaceLease | A session's worktree (`SessionRecord.worktreeFolder`, `branch`, `baseBranch`) plus a `ProjectServicesRegistry` lease per folder |
| Checkpoint | `ui/AdeTurnCheckpoints`: git tree objects at `refs/editora/turns/<chat>/<n>` and `<n>-end` |
| Decision | `SessionContinuity.Decision` (ANSWER, PLAN_APPROVED, …) in `sessions/<id>.continuity.json` |
| ObjectiveEvent | Nothing objective-level. The nearest is the transcript log `sessions/<id>.jsonl`, which has no sequence numbers |
| Scope Guard | `ui/AdeOutsideTask` (H8) |
| Steering Queue | The prompt queue (`AdeChatActions.queues`), persisted, plus steer-while-busy (`adeEnterDuringTurn`) |
| Session Replay | The read-only past chat from its log (`AdeChatLogs.closedView`) |
| Hybrid perspective | Nothing. "Both" in Start with opens two windows, and `AdeSplitView` shows two chats |

## 3. Reusable capabilities (what the objective layer stands on)

| Capability | Where | What the objective layer can use it for |
| --- | --- | --- |
| Live session with no panel, N views | `ui/AgentSession` + `AgentSession.Place`, `session/TranscriptModel` | An objective's run is a session; nothing new to run an agent |
| One list of chats, ordered writes, downgrade backups | `session/SessionCatalog` (schema 3), `SessionCatalogs.run` | The pattern for the objective store, its write chain and its downgrade copies |
| Atomic writes | `io/AtomicFileWrite.write/writeIf` | The objective index |
| Append-only, redacted, owner-only log | `session/TranscriptLog` (`v:1`, `rw-------`) | The pattern for `objectives/<id>.events.jsonl`, which adds a sequence |
| Worktree per session, base branch, dirty tree never carried | `ui/AdeWorktrees.create` (:146), `AgentWorktrees`, `AdeWorktreeChoice` (default on) | "Isolated worktree" policy. The blueprint's "never silently modify a dirty tree" already holds |
| Worktree setup file with SHA-256 approval | `ui/AdeWorktreeSetup` (`.editora/worktree.json`), `TrustStore.worktreeSetups` | The trust model for repository recipes (`.editora/workflows/`) |
| Workspace revision as a tree hash | `AdeTurnCheckpoints` (`write-tree` through a private index, :261, :277) | The `WorkspaceRevision` that evidence records and that decides staleness, dirty tree included |
| Restore, fork, rewind | `AdeTurnCheckpoints.restoreInto` (:234), `AdeChatLifecycle.forkAt` (:700), `AdeRewind` | Checkpoint timeline; alternative implementations as forks |
| Decisions that survive restart and compaction | `ui/AdeDecisions`, `SessionContinuity` (`note` re-sent after compaction) | Keeping the objective's brief in front of the agent after a compaction |
| Claimed-but-not-checked verdict | `session/TurnEvidence` (`Chip`, `Verdict`, `CLAIM` regex) | "Never confuse agent claims with observed results", per turn |
| Test runs | `test/TestRun` (tool, args, start, finish, `exitCode`, tree), `project/TestRunTracker` (last run only) | Evidence source, once a run records its revision |
| Coverage of changed lines | `ui/AdeUntestedChanges` (T2), MCP `coverage_of_changes` | A "new code is covered" criterion |
| Out-of-scope changes | `ui/AdeOutsideTask` (RISK, CONFIG, LOCKFILE, GENERATED, FORMATTING, NOT_IN_PLAN) | Scope Guard, once constraints declare a scope |
| Review threads, persisted, anchored | `config/ReviewThread` in `reviews.json`, `review/ReviewAnchors`, `review/AiReview` | Review metadata, AI review findings per objective |
| Per-file reviewed marks that go stale | `ui/AdeReviewed` (SHA-256 per file in `SessionRecord.reviewedFiles`) | "Re-review affected groups after changes" |
| Integration actions, each confirmed | `ui/AdeCommit`, `AdeWaysBack` (CAS on the base ref), `AdeOpenPr`, `AdeShipTrack` | INTEGRATING state; integration stays an explicit action |
| Outward gate | `agent/AgentOutward` (OWN_PUSH allowed; PUSH, FORGE, PUBLISH, DEPLOY, MAIL ask) | Policy for publish actions |
| Agent-callable session tools | `ui/AdeSessionTools` (`start_session`, `send_to_session`, `list_sessions`) via the chat's MCP token | The channel for `request_decision`, `report_progress` and similar objective tools |
| Side sessions with parent links | `SessionRecord.parentId`, `startedBy`, `SessionCatalog.MAX_DEPTH = 2` | Roles (tester, reviewer) as side sessions of one objective |
| Attention model and notifications | `AdeAttention`, `AgentAttention.Notice`, `AdeSinceYouLeft`, `session/AttentionStats` (weekly files) | Mission Control's attention inbox; the blueprint's metrics (interruptions per objective) |
| Pane host with lazy panes | `AdePanes.build` (:1179), `AdePane`, `AdeWindowState.PANES` (11 ids) | An Objective pane is about six touchpoints |
| YAML parsing | `jackson-dataformat-yaml` already a dependency (`module-info.java:13`) | Recipes, if adl wants YAML rather than JSON |

## 4. Gap analysis, feature by feature

Verdict legend: **Have** (works as the blueprint asks), **Extend** (exists at session or turn level and needs lifting
to the objective), **New** (nothing to build on), **Defer** (later phase), **Conflicts** (reopens an earlier decision).

| § | Blueprint feature | What exists | Gap | Verdict |
| --- | --- | --- | --- | --- |
| 1 | Objective as durable contract | Nothing. A chat's title and first prompt are the only "outcome" | Entity, store, criteria, policy, revisions | **New** (slice) |
| 2 | Objective workspace: nav / tabs / inspector / steering | Three columns: sidebar, transcript + composer, one side pane. Diff, Plan, Run / Test, History, Git and PR panes exist | An objective view that groups the panes it already has. No tabbed centre view exists (no route abstraction in `AdeChatSide`) | **Extend** (pane in slice, workspace later) |
| 2 | Show current action, last progress, raw events apart | `AdeWorkSummary`, `AdeLooksStuck`, Show Every Step toggle, History pane | Objective-level "last meaningful progress" | **Extend** |
| 2 | Keep panel sizes and selection across restarts | `ade-state.json` keeps columns and the pane shown | Selected objective | **Extend** (small) |
| 3 | Mission Control, cross-project | Sidebar = projects with a Needs you group; Ctrl+K jump; transcript search | A landing view of objectives by attention; counts without fake percentages | **Extend**, but see Conflicts |
| 3 | No fabricated percentage | `AdePlanPane` shows "N of M done" from real plan entries | Keep it that way | **Have** |
| 4 | Composer: outcome + optional criteria, constraints, recipe, model, budget, isolation | `AdeStartScreen` and `AdeNewSessionDialog.Request`: prompt, agent, model, mode, place (worktree/folder), base branch, issue, attachments | Criteria, constraints, recipe, budget fields | **Extend** |
| 4 | Autonomy separate from tool permissions | One axis only: the agent's permission mode (`ClaudeCli.Mode`, `EditoraAgent.Mode`, ACP modes) | An autonomy policy that decides gates (plan approval, decisions) independently of tool permissions | **New** |
| 4 | Isolated worktree by default; never touch a dirty tree | Default on per project (`AdeWorktreeChoice.DEFAULT`); uncommitted changes are not carried | — | **Have** |
| 5 | Plan steps as durable entities (deps, owner, evidence, revision) | ACP `PlanEntry(content, status, priority)` replaced wholesale per update; `PlanRun` per turn in memory (cap 100); never logged | Stable step identity, persistence, dependencies, revisions | **New** (phase 3) |
| 5 | Don't mark complete on prose alone | `TurnEvidence` flags claims without a later check, per turn | Per-step evidence | **Extend** |
| 6 | Decision Inbox: structured request, persisted, resumes affected scope | Plan approvals and questions (AskUserQuestion) answered on cards; answers recorded in continuity; **pending requests are lost at restart** | Structured request (alternatives, trade-offs, recommendation, risk, blocking scope), pending-survives-restart, ADR export | **New** (phase 2) |
| 6 | Distinguish architectural decisions from permission requests | The code distinguishes permission vs question vs plan (`isQuestion`, `AdePlanApproval`) | An architectural kind the agent can raise | **Extend** |
| 7 | Roles, per-role models, ownership, reviewer read-only | Subagents (display only), side sessions (inherit agent and model; mode clamped), AI review as a read-only second agent | Role field, per-role model, objective-level ownership | **Defer** (phase 4); partly **Conflicts** |
| 8 | Semantic review groups by intent / criterion / step | Diff pane scopes (turn, since review, uncommitted, branch, commit), per-hunk Keep/Undo, per-file reviewed marks, review mode, AI review | Grouping by criterion or step; accept / request revision as metadata | **Extend** (phase 3) |
| 9 | Evidence: command, exit, timestamp, revision, staleness | `TestRun` has start, finish, exit code, but no revision and no command string; tracker keeps the last run only; `TurnEvidence` is a regex over output; coverage staleness is mtime | An evidence record with a revision and staleness by revision | **New** (phase 3) |
| 9 | Fail-before in-app | CI only (`scripts/ci/fail-before.sh`, `FailBefore.java`), Maven-specific, and it doesn't check "for the right reason" | An in-app run on the base checkpoint | **New** (phase 3) |
| 10 | Timeline: inspect, compare, fork, restore | Turn checkpoints, fork from here, rewind, worktree snapshots; Diff pane picks a turn | Objective timeline view; compare two arbitrary checkpoints; labelled checkpoints | **Extend** |
| 11 | Context inspector | `AdeContextPopover` (CLI `get_context_usage`), `AdeUsageRing`, compaction marker (H9) | Pin / exclude, provenance | **Extend**, agent-dependent |
| 12 | IDE / ADE / Hybrid; switching never restarts agents | Two windows over one process; one chat shown in both (`WindowManager.liveIdeChat`); the IDE's agent layout | A hybrid layout (editor + objective) | **Defer**; see Conflicts |
| 12 | Take Over: pause agent writes at a safe boundary | Nothing. Stop ends the turn | A write hold for the session | **Defer**; feasible only for writes Editora sees (section 6, R4) |
| 13 | Workflow recipes `.editora/workflows/*.yaml` | `.editora/` holds `agent.md`, `worktree.json`, `settings.json`, `run-configurations.json`, `reviews.json`, `debug-adapters.json`; `AcpFsGuard` refuses agent writes to `.editora/` | Schema, trust, stages and gates | **New** (phase 3) |
| 14 | Autonomy Budget (time, tokens, cost, ops) | Enforced only for the Editora Agent (`costCapUsd`, `maxSteps`); watch-only `LoopWatch` for all agents; plan usage display | Per-objective budget; enforcement for external agents can only be "stop the turn" | **Defer** (phase 4) |
| 14 | Conflict Radar | Worktrees isolate; `AdeWaysBack` refuses on conflict at integration | Detect overlapping objectives early (changed-path intersection) | **Defer**, cheap later |
| 14 | Artifact Explorer, Explain This Change | History pane (prompts and artifacts), turn summaries, recap | Objective-level artifact list | **Extend** |
| 15 | 13 lifecycle states, transition validation, idempotent commands | Five statuses, no rules; `markedDone` flag; derived ship track | The whole state machine | **New** (slice) |
| 15 | Restart recovery reconciles processes and workspace | Load resets WORKING/NEEDS_YOU to IDLE; queued prompts come back paused; chats resume on demand | Objective-level reconciliation | **New** (slice) |
| 15 | Durable state apart from UI projections | Catalog vs derived row marks, ship track, ready-to-merge | — | **Have** (pattern to follow) |
| 16 | Feature flags, migration tests | No general flag system; Alpha pills; per-feature `ade*` settings | An experiment switch | **New** (small) |

### Where the blueprint reopens earlier decisions

These were decided before, with reasons. The blueprint does not argue against those reasons, so each needs adl's
call rather than a silent reversal.

| Earlier decision | Where | Blueprint |
| --- | --- | --- |
| Skip "a kanban of sessions by state": the sidebar's status grouping carries it | [round 2, Skip](../../ade-ux-comparison-round2-2026-12-12.md) | Mission Control's columns (attention / running / completed) are that kanban |
| Skip Best-of-N: worktrees by hand give the same | round 1 and round 2 | §10 "fork can compare Spring Retry versus Resilience4j" |
| Skip coordinator agents; task board is a non-goal | round 2, [ade-side-sessions.md](../../ade-side-sessions.md) Non-goals | §7 coordinator / implementer / tester / reviewer |
| No shell abstraction; IDE and ADE are two windows, the agent layout is the IDE's mode | ADR 0023 | §12 three perspectives with one switcher, including Hybrid |
| Sidebar grouped by project, status grouping dropped (2026-12-10) | [ade-projects.md](../../ade-projects.md) decision 3 | Objective navigation by running / needs attention / review / completed |
| `/goal` that refuses early stops without evidence: *adopt later* | round 2, harness-wants "Later" | The heart of §9. This one the blueprint *advances*, not reverses |

My read: the objective layer stands on its own merits, and none of these reversals is needed for it. Mission
Control can be a list sorted by attention rather than columns. Forks already exist. Roles can wait. Hybrid can wait
for the dogfood verdict on the two windows.

## 5. Missing abstractions

1. **`Objective`**: id, project, outcome, criteria, constraints, policy, state, revision, run ids, created/updated.
2. **`ObjectiveState` and its transition table**, with idempotent commands. Nothing like it exists: every
   `withStatus` is accepted (`SessionRecord.java:508-538`).
3. **`ObjectiveEvent` log with a sequence number.** No Editora log has sequence numbers, and only some transcript
   lines carry `at`.
4. **`Criterion`** with a kind (manual, test, build, diagnostics, coverage, review) and a status (unverified, met,
   not met, stale).
5. **`WorkspaceRevision`**: HEAD commit plus the tree hash of the working tree. `AdeTurnCheckpoints` computes tree
   hashes already; nothing names the concept or carries it on test runs or diagnostics.
6. **`Evidence`**: criterion, source (observed by Editora vs parsed from agent output vs reported by the agent),
   command, exit status, start/finish, revision, summary.
7. **`PlanStep` with stable identity.** ACP sends a fresh list each time, so identity has to be inferred
   (content match plus position) or supplied by an Editora tool.
8. **`DecisionRequest`** that is persisted while pending. Today's permission requests live in the `TranscriptModel`
   and die with the agent.
9. **`ObjectivePolicy`**: autonomy (plan-only, collaborative, autonomous), isolation, integration rule, budget. It
   is separate from the agent's permission mode, which stays where it is.
10. **`Recipe`**: stages, required evidence kinds, gates; loaded from a trusted, approved file.

## 6. Architectural risks

| # | Risk | Mitigation |
| --- | --- | --- |
| R1 | **Two units of work.** Sessions and objectives side by side confuse more than either alone | The objective is optional and *wraps* sessions. The sidebar stays the session list, with a mark on rows that belong to an objective. A one-session objective is the common case |
| R2 | **State drift** between session status and objective state | One owner per fact. The objective stores only what the user decided (criteria, accept, cancel, give up) and what it observed. Run activity reaches it through a pure reconciler fed by catalog changes. Terminal states (COMPLETED, FAILED, CANCELLED) come only from a user command, never from inference |
| R3 | **Agents don't know the contract.** ACP has no criteria, objective or structured decision | Agents learn about the objective two ways. A **brief** goes with the next prompt and is re-sent after compaction, through the H9 note path. **MCP tools** (`objective_get`, `request_decision`) come through the chat's MCP token, as `AdeSessionTools` does. Evidence is never taken from the agent's word (R6) |
| R4 | **Honest restart semantics.** A running turn cannot resume after quit, and pending permissions die (`SessionCatalog.java:808`) | Restart puts a RUNNING objective into PAUSED with reason *interrupted*, and names what was lost. It never claims background continuity. Pending `DecisionRequest`s are the objective's own and do survive |
| R5 | **`AdeSessions` is already 5,210 lines** | No objective logic goes there. The pane, the reconciler adapter and the commands live in their own `ui/AdeObjective*` classes. They hook in through the catalog observer and `AdeWindow.Content.register` |
| R6 | **Evidence quality differs by agent.** `run_tests` and the Run / Test pane are observed by Editora. A Claude CLI `mvn test` in Bash is only output text that `TurnEvidence` parses with a regex | Every evidence record carries its provenance. Only *observed* evidence can satisfy a TEST or BUILD criterion. *Parsed* evidence shows as "reported, not observed" |
| R7 | **Take Over and budgets can't reach writes Editora doesn't see.** Claude CLI and external ACP agents run their own shell | The pause is defined as "at the next turn boundary", plus a write hold on the paths Editora mediates (ACP `fs/*`, MCP edits, `ProjectFileWriter`). Budgets for external agents are watch-and-stop, not prevention. The UI says so |
| R8 | **Startup and the IDE.** `AdeClassesNotLoadedTest` forbids ADE classes on an IDE launch | `com.editora.objective` loads only from ADE code, and only when the switch is on. Add it to the test's forbidden list |
| R9 | **Package cycles** (`ArchitectureTest` ratchet, 41 edges) | `objective` depends on `io` only. It holds session ids as strings and never imports `session` or `ui`. `ui` adapts |
| R10 | **Risk review and size.** Settings migrations, agent access (new MCP tools) and trust are risk paths; more than 2,000 production lines fails `Risk review` | Keep the slice small (section 8) with no settings migration. Later slices that add MCP tools or a setting say so in the PR and wait for `adl-reviewed` |
| R11 | **Evidence revision touches shared code.** `TestRun` is the IDE's too | Record the revision in the ADE's tracker adapter first (tree hash at run start, off the FX thread), not in the runner |
| R12 | **Privacy in the event log** | Same as `TranscriptLog`: owner-only file, `SecretRedactor`, no tool output stored, only ids, counts, exit codes and short summaries |
| R13 | **Perf** | No hot path is touched. The reconciler runs on catalog changes, at most once a frame through the FX hand-off the catalog observers already use. The per-change perf rule still applies: say "no hot path touched" in each PR |

## 7. Proposed architecture

```
ADE window (ui)                                     com.editora.objective (pure, @NullMarked, io only)
  AdeObjectiveCard (over the transcript; was a pane)   Objective, Criterion, ObjectivePolicy (records)
  AdeObjectives  (adapter, one per window) ──────►     ObjectiveState + ObjectiveTransitions (table, pure)
    · catalog observer → ObjectiveReconciler            ObjectiveCommand (idempotent by effect; no command id)
    · commands ade.objective*                           ObjectiveEvent (seq, at, kind, data)
    · brief → next prompt (H9 note path)                ObjectiveStore: objectives/index.json (atomic)
  (row mark: not built in O1)                                        objectives/<id>.events.jsonl (append)
                                                        ObjectiveStores.of(shared): ordered write chain
  existing: AdeSessions, AdeChatLifecycle,           ObjectiveReconciler (pure): runs' statuses → commands
            SessionCatalog (unchanged)
```

- **Objectives hold their runs.** `Objective.runIds` lists session ids. The session catalog is **not** changed: no
  schema 4, no downgrade work, and deleting `objectives/` returns the app to today. A reverse map is built in
  memory. If the experiment graduates, `SessionRecord.objectiveId` can come later with the catalog's existing
  downgrade machinery.
- **Store.** It follows `SessionCatalog`:
  - a `View` snapshot for lock-free reads;
  - whole-index atomic writes;
  - a corrupt index moved aside;
  - a `SCHEMA_VERSION`, with a `v<n>.bak` copy kept when an older build reads a newer index.

  Events are appended with a per-objective monotonically increasing `seq`, and the store rebuilds `seq` on load
  from the last line. Shape pinned in `StoreShapeGuardTest` like `SESSION_CATALOG_PINNED`. The write chain is its
  own (`ObjectiveStores.of(shared)`), registered with `SharedConfig.awaitAtQuit`.
- **State machine.** The enum holds all thirteen blueprint states. The slice drives eight of them: DRAFT, READY,
  RUNNING, WAITING_FOR_DECISION, PAUSED, REVIEW_READY, COMPLETED, CANCELLED (plus FAILED by user command).
  `ObjectiveTransitions.apply(state, command)` returns the new state or a refusal with a reason. A command whose
  effect already holds changes nothing (as built there are no command ids).
- **Reconciler (pure).** Its input is the objective, its runs' `SessionRecord.Status`, and whether a run is live.
  Its output is commands.

  | Run status | Objective goes to |
  | --- | --- |
  | WORKING | RUNNING |
  | NEEDS_YOU, or a pending objective decision | WAITING_FOR_DECISION |
  | DONE | REVIEW_READY (VERIFYING from phase 3) |
  | FAILED | WAITING_FOR_DECISION, reason *run failed* ("retry or give up") |

  At load, RUNNING with no live run becomes PAUSED, reason *interrupted*. Terminal states are never produced here.
- **Threading.** Store writes run off the FX thread on the chain. Observers hand to the FX thread with
  `Platform.runLater`, as the catalog's do. The card follows the shown chat's objective (as built; the plan had a pane).
- **The agent's view.** The brief is the outcome, the criteria and the constraints as a short Markdown block. It is
  queued as a one-time note on the next prompt and re-sent after compaction through `SessionContinuity`'s note.
  The MCP tools come in phase 2.

## 8. The smallest end-to-end slice (O1)

> **As built (2026-12-16):** a card over the transcript instead of the side pane; no row mark; no DRAFT step (Make
> goes to READY); idempotency by effect instead of command ids; the event log holds no free text; one FX test class
> covers the restart too. Details, and two bugs the app check found, in [objectives.md](objectives.md).

Goal: the blueprint's phase 1 exit gate, cut to what proves the foundation.

1. Create an objective from an existing chat.
2. Restart restores it.
3. Existing IDE and ADE behaviour is unchanged.

**User story.** In a running or finished ADE chat, the user runs *Session ▸ Make Objective…*. A small dialog takes
the outcome (pre-filled from the chat's title) and zero or more acceptance criteria, one per line. The Objective pane
opens and shows:

- the outcome;
- the state pill;
- the criteria as manual check rows (who and when, kept);
- the run (this chat);
- the last ten events;
- Accept, Cancel and Give up.

The agent gets the brief with the next prompt. As the chat works, waits and finishes, the objective moves through
RUNNING, WAITING_FOR_DECISION and REVIEW_READY. After a restart, the objective shows PAUSED (*interrupted*) if a turn
was cut off, otherwise its last state. Accept → COMPLETED is refused while a criterion is unchecked, unless the user
confirms "accept with unmet criteria" (recorded as such).

**Files.**

| New / changed | What |
| --- | --- |
| `objective/package-info.java` | `@NullMarked` |
| `objective/Objective.java`, `Criterion.java`, `ObjectivePolicy.java` | Records with `withX` copies, like `SessionRecord` |
| `objective/ObjectiveState.java`, `ObjectiveCommand.java`, `ObjectiveTransitions.java` | Enum, sealed commands, pure transition table |
| `objective/ObjectiveEvent.java`, `ObjectiveEventLog.java` | Sequenced, append-only JSONL, redacted, owner-only |
| `objective/ObjectiveStore.java`, `ObjectiveStoreJson.java`, `ObjectiveStores.java` | Index, Jackson tree read/write as `SessionCatalogJson`, ordered chain |
| `objective/ObjectiveReconciler.java` | Pure: run statuses → commands |
| `objective/ObjectiveBrief.java` | Pure: objective → Markdown brief |
| `ui/AdeObjectives.java` | Per-window adapter: catalog observer, reconciler, commands, brief hand-off |
| `ui/AdeObjectivePane.java`, `ui/AdeObjectiveDialog.java` | The pane and the Make Objective dialog |
| `config/AdeWindowState.java` | `objective` in `PANES` (tolerant read; no schema bump needed, to be confirmed by `StoreShapeGuardTest`) |
| `ui/AdePanes.java` | Build and icon cases |
| `ui/AdeSessions.java` | Two lines: register the commands, feed the adapter. Nothing else |
| `ui/AdeSessionList.java` / `AdeRowIndicators.java` | An objective mark on member rows |
| 11 message catalogs, `ade.css` | Strings, pane styles with the existing tokens |
| `docs/design/ade/objectives.md`, `docs/subsystems/ade.md` | As built |

**Switch.** The experiment is off unless `-Deditora.adeObjectives=true`. Off, no command is registered, no pane
appears and `objectives/` is never read. This avoids a settings migration (a risk path) during the experiment; a
real setting comes if it graduates. That is decision D2 below.

**Tests.**

| Test | Checks |
| --- | --- |
| `ObjectiveTransitionsTest` | Every legal and illegal transition; a repeated command id is a no-op; terminal states only by user command |
| `ObjectiveReconcilerTest` | Each run status maps as in section 7; restart reconciliation; multiple runs (any WAITING wins over WORKING) |
| `ObjectiveStoreTest` | Round trip, corrupt index moved aside, unknown fields kept out, a newer schema keeps a `.bak` copy, events' `seq` continues after reload, owner-only permissions |
| `ObjectiveStoreWritesTest` | Ordered writes; drained at quit |
| `ObjectiveBriefTest` | Brief text, redaction |
| `StoreShapeGuardTest` | New pin for the index shape |
| `AdeClassesNotLoadedTest` | `com.editora.objective` not loaded on an IDE launch |
| `ArchitectureTest` (unchanged) | `objective` adds no cycle |
| `AdeObjectivesFxTest` | With `FakeAcpAgent`: make an objective from a chat; prompt → RUNNING; permission → WAITING; turn end → REVIEW_READY; brief sent once and again after a compaction; Accept refused with unchecked criteria; switch off → no command, no pane |
| `AdeObjectivesRestartFxTest` | Quit mid-turn, reopen → PAUSED (*interrupted*); finished → REVIEW_READY kept |

**UI acceptance recipe (manual, Linux then macOS/Windows smoke).**

1. Start with `-Deditora.adeObjectives=true`, open a Git project in the ADE and start a chat.
2. Make Objective with two criteria. Check that the card shows READY.
3. Send a prompt and watch RUNNING. Answer a permission and watch WAITING_FOR_DECISION, then RUNNING again.
4. When the turn ends, check REVIEW_READY.
5. Quit mid-turn on a second prompt and relaunch. Check PAUSED (*interrupted*) and that the event list explains it.
6. Tick one criterion and try Accept. Check that it is refused with the reason. Tick the other and Accept: COMPLETED.
7. Relaunch without the property. Check that no command, pane or row mark exists, and that the chat behaves as
   before.

**Size estimate.** About 1,400–1,800 production lines and 1,200 test lines, under the 2,000-line risk line. No risk
path is touched: no settings migration, no new MCP tool, no trust change.

## 9. Roadmap after the slice

The plan was one PR a step on `exp/ade-objectives`, never `master`, each gated on adl's review. In the end the steps were
commits on that branch, and one PR ([#2517](https://github.com/adriandeleon/Editora/pull/2517)) brought them all to `master`.

| Step | Scope | Key classes | Exit gate |
| --- | --- | --- | --- |
| **O1** Foundation | Section 8 | `objective.*`, `AdeObjectives`, `AdeObjectivePane` | Section 8 tests and recipe |
| **O2** Objective composer (built 2026-12-17; the criteria-proposing first turn left for O3) | An Objective toggle on `AdeStartScreen` and in `AdeNewSessionDialog.Request`: outcome, criteria, constraints, autonomy (plan-only = Plan mode and a plan gate; collaborative = gate plan and decisions; autonomous = no gates beyond permissions). Optional first turn in plan mode that proposes criteria for confirmation | `AdeObjectiveComposer`, `ObjectivePolicy.Autonomy` | New objective from the start screen; autonomy and permission mode set independently; plan-only never leaves Plan mode |
| **O3** Decisions (built 2026-12-17; ADR export and the Editora Agent left out) | MCP `request_decision` and `objective_get` through the chat token (as `AdeSessionTools`). Pending requests are stored in the event log and survive restart. Answering sends the answer as the next prompt; approval resumes only that run. Optional ADR export to `docs/decisions/` as a draft file | `objective.DecisionRequest`, `AdeObjectiveDecisions`, `mcp` tool entries | Blocked decision survives restart; silence is never approval; permission requests stay separate. Needs `adl-reviewed` (agent access) |
| **O4** Evidence (built 2026-12-17: test runs only; builds, diagnostics and IDE-window runs left out) | `WorkspaceRevision` (HEAD + tree hash, from `AdeTurnCheckpoints`' private-index `write-tree`). Evidence records from observed test runs, builds and diagnostics, with provenance. Staleness = the revision moved on a path the evidence covers. Criteria of kind TEST or BUILD are met only by observed evidence at the current revision | `objective.Evidence`, `WorkspaceRevision`, `AdeEvidenceRecorder` | Real test output links to criterion and revision; an edit after it marks it stale; a claim alone never meets a criterion |
| **O5** Fail-before (built 2026-12-17: Maven and Gradle; the agent not told, no criterion requires it) | Run a named test on the base checkpoint (scratch worktree, as `FailBefore.java` does) and record "failed before, for reason X" (assertion vs compile error vs other) | `objective.FailBefore` (ported from `scripts/ci/FailBefore.java`) | A compile error is told apart from an assertion failure; the result is evidence |
| **O6** Durable plan (built 2026-12-17: no owners, no turn → step record; Plan pane unchanged) | Plan steps with stable ids, inferred from ACP plan updates (content + position matching) or set by an `objective_plan` tool. Revisions are logged; a material scope change is surfaced; dependencies are kept when the tool supplies them | `objective.PlanStep`, `PlanMatcher` | A plan survives restart; renamed steps keep their id; step done needs evidence when it names a check |
| **O7** Mission Control + workspace (built 2026-12-17: no chord, not the landing page; views are the existing panes) | A centre state like `AdeStartScreen`: objectives sorted by attention (decisions, review-ready, running, done), dense list, search, Ctrl+K. An objective workspace groups existing panes (Overview, Plan, Diff = Changes, Run / Test = Tests, History = Activity) | `AdeMissionControl`, `AdeObjectiveWorkspace` | Keyboard only; no percentages; deep links from notifications |
| **O8** Semantic review (built 2026-12-17: whole files, not hunks; the turn → step mapping recorded at each turn's end, from its checkpoints) | Review groups by criterion and plan step, from turn → step mapping and `AgentChangeSets` turns; accept / request revision as persisted metadata; re-review when `AdeReviewed` fingerprints change | `objective.ReviewGroup`, `AdeObjectiveReview` | Accepting a group applies nothing; dependent hunks move together |
| **O9** Recipes (built 2026-12-17: approvals in `objectives/recipes.json`, not the trust file; a stage's gate is a sign-off criterion) | `.editora/workflows/*.json` (or YAML, D5): stages, required evidence kinds, gates. Trust: folder trust **and** per-file SHA-256 approval like `worktree.json`. A recipe can never widen permissions | `objective.Recipe`, `RecipeLoader` | A tampered recipe asks again; no permission escalation (test) |
| **O10** Orchestration and budgets (built 2026-12-18: cost, not tokens, as agents report no spent tokens; roles coordinate through side-session notes) | Roles as side sessions with a role and a model; reviewer in Plan mode; budgets (time, turns, tokens where reported) that stop the turn for external agents and cap the Editora Agent | `objective.Role`, `objective.Budget` | Two roles coordinate on one objective; budget overrun stops and records |
| Later | Hybrid perspective, Take Over, Conflict Radar, checkpoint compare, alternative implementations | — | After the ADE dogfood verdict (ADR 0023) |

The blueprint's own phases map onto this as: phase 1 = O1–O2, phase 2 = O3 plus what worktrees, checkpoints and
concurrency already give, phase 3 = O4–O6, O8–O9, phase 4 = O10. Mission Control (O7) is moved after evidence
because it has little to show until objectives carry evidence.

**Metrics.** The blueprint asks for baselines first. `AttentionStats` already counts asks, waits and Not verified
per week. Adding an objective id to its counts gives "interruptions per objective" without new instrumentation.

## 10. Decisions (adl took all ten as recommended, 2026-12-16)

| # | Question | Recommendation |
| --- | --- | --- |
| D1 | Is the objective an optional wrapper over sessions (sessions stay first-class), or does it replace the session as the sidebar's unit? | **Wrapper.** It keeps every built feature and the IDE's Chats list, and the experiment stays reversible |
| D2 | Experiment switch: a system property, or a real Alpha setting now? | **System property** during the experiment: no settings migration, no risk path. A setting if it graduates |
| D3 | Where does the objective link live: `Objective.runIds`, or `SessionRecord.objectiveId` (catalog schema 4)? | **`runIds`** for the experiment. The catalog stays untouched |
| D4 | Does the slice tell the agent? (brief with the next prompt, re-sent after compaction) | **Yes**, it is cheap and makes criteria matter. The MCP tools wait for O3 |
| D5 | Recipes in YAML (`jackson-dataformat-yaml` is already a dependency) or JSON like the rest of `.editora/`? | **JSON**, for consistency with `worktree.json` and one parser path. YAML only if adl prefers to read it |
| D6 | Mission Control: columns as mocked, or an attention-sorted list (round 2 skipped a kanban)? | **Sorted list** with a dense option |
| D7 | Roles and coordinator agents (reopens a round 2 skip) | **Defer** to O10, after the single-agent lifecycle proves out |
| D8 | Hybrid perspective and Take Over (ADR 0023: no shell abstraction) | **Defer** until the ADE dogfood check gives its verdict |
| D9 | Accept with unmet criteria: allowed with a recorded override, or refused? | **Allowed with an explicit, recorded override.** The blueprint's "explicitly accepted deliverable" |
| D10 | Branching: every step a PR against `exp/ade-objectives`, merging to `master` only after a review of the whole experiment? | **Yes**, as `feat/ade` did |

## 11. Side findings

- `docs/ade-harness-wants.md` line 3 still says "plan only, nothing built". H1–H12 are built and H4, H6, H8, H9, H10
  are in the code. A one-line fix on `master`, apart from this experiment.
- `ReviewFileGroups` (source, tests, config, docs, generated) is used only by `PatchReviewPane`, not by the ADE's
  review mode. It is a cheap first grouping for O8 even before criteria exist.
- The fail-before CI check does not check that the test fails *for the right reason* (any failure counts). O5's
  classification could feed back into `scripts/ci/FailBefore.java`.
