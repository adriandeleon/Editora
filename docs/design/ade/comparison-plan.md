# Closing the blueprint comparison: plan (C1–C14)

Status: plan, 2026-12-18; E1–E8 taken as recommended; C1 to C14 built (see
[objectives.md](objectives.md#c1-the-objectives-own-views)) and merged to `master` on 2026-12-26
([#2517](https://github.com/adriandeleon/Editora/pull/2517)), off by default. Source: [blueprint-comparison.md](blueprint-comparison.md) at `6ebfdfc2e`.
Problems 1 and 2 are fixed (`73800b670`). This plan covers everything else the comparison lists: problem 3, every
**Partly** and **Not built** row of the section table, the phase gates not met, and each mockup gap.

Order follows the blueprint's own priority: a reliable single agent first, then control, then orchestration, then
the features D8 held until the dogfood verdict. Each step was one commit on `exp/ade-objectives`, behind
`-Deditora.adeObjectives=true`, with the same rules as O1–O10 (tests that fail before, strings in all 11 catalogs,
no paid agent in tests, push only on your word). Rough size: O-steps averaged about 2,500 lines; this is 14 more.

## Decisions to take first

| # | Decision | Recommendation | Why |
| --- | --- | --- | --- |
| E1 | Where the objective's views live | **The side panes.** Plan, Changes, Tests and Activity each get an *Objective* section at the top of their existing pane when the shown session belongs to an objective. The card slims to header, decision, bar, one status line and actions. | Fixes problem 3; matches the mockups' tabs without a new full page; keeps D1 (wrapper) and O1 (no new side pane). Alternative: a full-page objective workspace replacing the transcript (closest to the mockups, biggest change, hides the chat the blueprint keeps as the steering surface). |
| E2 | The items D8 held until the dogfood verdict (C11–C13: Context Inspector, perspectives and Take Over, Conflict Radar, alternatives) | **Build them now, last.** | You asked for all; last means they build on C1–C10. |
| E3 | The five states nothing enters (DRAFT, PLANNING, PAUSING, VERIFYING, INTEGRATING) | **Enter them** (C2). | The blueprint's lifecycle; removing them is a schema change for nothing. |
| E4 | Defer on a decision | **Offer both**: *Defer, keep blocked* (the mockup) and *Defer, go on* (today's). | The mockup and today's behaviour are both useful. |
| E5 | Features that need an agent turn (suggested criteria, Explain This Change, alternatives, Agent Handoff) | **Always the objective's own agent** (the lead or a visible side session), never a hidden call; tests use FakeAcpAgent. | Cost stays in the budget (O10) and visible. |
| E6 | Recipes' format | **Stay JSON** (D5). | Already shipped on the branch; YAML adds a parser for nothing. |
| E7 | Metrics | **Local only**, from the store; no telemetry. | Editora sends nothing today. |
| E8 | A coordinator (§7) | **A fourth role kind, COORDINATOR**, held in Plan mode, that assigns steps; the lead stays the implementer. | Additive to O10; no change for objectives without one. |

## Steps

### C1. The objective's own views (problem 3, §2, E1) — done

- **Plan pane**: the objective's plan (steps, status, dependencies, done-when criterion, scope changes) above the
  session's lists; *Plan 2/5* opens it. Works for a closed session too.
- **Changes** (Diff pane): the review groups move here from the card, with *+n / −m* per group and a header of files,
  lines and the newest test result (the review mockup's header).
- **Tests** (Run pane): criteria with their evidence and fail-before, moved from the card.
- **Activity** (History pane): the objective's events, newest first (C10 grows it into the timeline).
- The card keeps the header, a waiting decision, the bar, one line (autonomy · budget · recipe · roles) and actions.
- Kept across restarts: which card is open, the Mission Control filter and Dense.

### C2. The lifecycle the blueprint draws (§15, E3, phase 2 gate) — done

- DRAFT: *Save as draft* in the composer; a draft has no run until Start.
- PLANNING: Collaborative or Plan only, while the plan waits for approval.
- PAUSING: Stop pressed, until the turn ends (then PAUSED).
- VERIFYING: the run is done and a test criterion's evidence is stale or its run is going.
- INTEGRATING: Accept with *Commit* or *Open PR* chosen, until the commit or PR exists; then COMPLETED.
- Pause, Resume and Review commands in the palette; a Pause control on the card.
- `--harness` as another name for `--ade` (§1).
- A test that runs two objectives at once in two worktrees (the phase 2 gate nobody tested).

### C3. What a glance should tell (§3, §4, workspace and Mission Control mockups) — done

- Card: branch, changed files, context %.
- Mission Control rows: changed files, what kind of decision waits (its question, short), how it ended (accepted,
  accepted with unmet criteria, committed, PR merged).
- Composer: a Budget chip (turns, minutes, cost) before the start; the Recipe chip always shown, with *No recipes:
  create one* when the project has none.
- Suggested criteria: the lead's first turn may propose criteria through an objective tool; they show as suggestions
  you accept or drop (E5).

### C4. Evidence beyond tests (§9, verification mockup) — done

- Kinds: build (compile or package exit), diagnostics (the language servers' errors and warnings at a revision, *no
  new issues* against the base), static analysis (SpotBugs, ESLint, … when run), artifact.
- The output's tail kept, size-bounded and redacted.
- Runs started in the IDE window recorded too.
- A criterion checked by a test method (`RetryPolicyTest#shouldLimitRetries`), not only a class.

### C5. Plan control (§5, plan mockup) — done

- An owner per step (lead or a role) and a checkpoint per completed step.
- Your edits: insert, reorder, retry, cancel, reassign; each a plan revision with source *you*, told to the lead.
- *Expected failure* as a step state, from fail-before.
- A graph view in the Plan pane beside the list (the dependencies exist already).

### C6. Decisions (§6, decision mockup, E4) — done

- Fields: affected components, blocking scope (the objective, or named steps only), expiry (expired: paused and said,
  never approved).
- Defer, keep blocked / Defer, go on.
- Export as an ADR (`docs/adr/NNNN-title.md`, the project's own folder if it has one).
- Answer from Mission Control: *Needs you* lists the decisions themselves, across objectives.

### C7. Semantic review (§8, review mockup) — done

- Hunks per group, inline, with the rationale the agent gave for the step.
- Group by intent (an intent per step in `objective_plan`) and by agent (run), beside step and criterion.
- Dependent hunks together; open in editor, references and diagnostics per hunk.

### C8. Roles (§7, agents mockup, E8) — done

- COORDINATOR role: assigns steps to roles through the plan's owner field (C5).
- Ownership: a role's edits outside its steps' files are flagged on the card.
- Writer roles in their own worktree, merged back through the lead's branch.
- Reports kept as artifacts on the objective, not only notes to the lead.

### C9. Recipes (§13) — done

- Permitted tools per stage (narrows the agent's tool list; never widens).
- Required artifacts per stage, and stage order enforced (a stage's gate before the next stage's steps).
- `agents/` and `policies/` beside `workflows/`, same trust and SHA-256 approval.

### C10. Timeline (§10, timeline mockup) — done

- Activity grows into a timeline: events and each turn's checkpoints, by step.
- Compare two checkpoints in the Diff pane; restore or fork the objective's run from one.

### C11. Context Inspector (§11, context mockup, E2) — done

- Per objective: usage by category (brief, files, tools, history), pinned files with where each came from,
  compactions; pin or exclude a file for the next turn; secrets shown as redacted.

### C12. Perspectives and Take Over (§12, perspectives mockup, E2) — done

- An IDE / ADE / Hybrid switch in the title bar; Hybrid = the IDE editor with the objective strip.
- Take Over: pause the agent, open its worktree in the IDE window; Resume tells the agent what you changed.
- The active worktree always shown.

### C13. Coordination extras (§14, E2, E5) — done

- Conflict Radar: two open objectives or roles touching the same files.
- Alternative implementations: one objective run twice in two worktrees, compared by evidence and diff, one kept.
- Agent Handoff: the lead moved to another agent or model, with the brief.
- Artifact Explorer: the objective's plans, reports, ADRs and test outputs.
- Explain This Change: on a hunk or group, asked of the lead.

### C14. Metrics (§16, E7) — done

- Per objective, local: interruptions (decisions, permission prompts), time to first review, review time, revisions
  asked, criteria met the first time, budget used. A Metrics view in Mission Control, with the store's own history as
  the baseline.

Domain objects the blueprint names (AgentRun, WorkspaceLease, Checkpoint, Artifact, PermissionPolicy) come with the
step that needs them (C5, C8, C10, C13), not on their own.
