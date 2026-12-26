# Editora ADE
## Product vision & implementation blueprint
**Design proposal · December 2026 · Claude Code handoff**

## 1. Product thesis
Move from writing code to directing software engineering. Traditional IDEs are file-centric; coding harnesses are often conversation-centric; Editora ADE should be objective-centric. An objective is a durable engineering contract, not a chat session. The developer defines outcomes, delegates work, resolves decisions and verifies results. Chat remains a steering mechanism. Preserve the existing Claude Code-like interface as a useful execution surface rather than replacing it wholesale.

Editora's existing editor, JavaFX UI, LSP, Git, testing results and agent runtime are potential integration points; their actual interfaces and maturity must be verified in the repository. Support IDE, ADE and hybrid perspectives, including the proposed `--harness` launch mode. Do not assume that a particular model provider or multi-agent framework is required.

## 2. Objective workspace
![Objective workspace](assets/workspace.png)

Three resizable regions: objective navigation (running, needs attention, review, completed), central execution workspace (Overview, Plan, Changes, Tests, Activity), and contextual supervision inspector (agent, worktree, changes, verification, resources). Keep a compact steering composer available. Show current action, last meaningful progress, and pause/stop controls. Avoid streaming every tool event into the primary view; expose raw events in Activity. Preserve keyboard navigation, panel sizes and selection across restarts. Collapse the inspector on narrow windows.

## 3. Mission Control
![Mission Control](assets/mission-control.png)

Default ADE landing page: cross-project objective list with filters for running, blocked, review-ready, completed and failed. Prioritize actionable decisions above background work. Cards show actual completed plan steps, branch/worktree, last activity, tests and changed files; do not fabricate percentage completion. Provide a dense list alternative, search, sorting and keyboard commands. Notifications should deduplicate and deep-link to the relevant decision or review. Independent objectives may execute concurrently within resource and permission limits.

## 4. Objective composer
![Objective composer](assets/composer.png)

Start with a natural-language outcome; optionally expand structured acceptance criteria, constraints, context attachments, workflow recipe, model, budget and isolation. Agent may propose criteria and plan for developer confirmation when policy requires. Autonomy modes: plan-only (read-only investigation), collaborative (major decisions gated), autonomous (within explicit permissions). Separate autonomy from tool permissions. Default to isolated Git worktree for modifying objectives when supported; otherwise explain limitations and require a safe alternative. Never silently modify the user's dirty working tree.

## 5. Living execution plan
![Execution plan](assets/plan.png)

Represent plan steps as durable entities with dependencies, status, owner, evidence, revision and checkpoint. A simple list is default; graph is optional for branching workflows. Allow insert, reorder subject to dependencies, retry, cancel and reassign. Record plan revisions and surface material scope changes. Distinguish expected failing regression tests from unexpected failures. Do not mark a step complete based solely on model prose.

## 6. Decision Inbox
![Decision Inbox](assets/decision.png)

Structured request: question, context, alternatives, trade-offs, recommendation, affected components, risk, blocking scope and optional expiry. Developer can approve, reject, supply a custom answer or defer. Approval resumes only the affected execution scope. Persist decision and provenance; share with relevant agents and optionally export an ADR. Distinguish architectural decisions from tool permission requests. Never treat silence as approval.

## 7. Agent orchestration
![Agent orchestration](assets/agents.png)

Single-agent default; introduce coordinator, implementer, tester and reviewer roles only when useful. Shared objective, explicit task ownership, artifact exchange, per-role model selection, resource budgets, cancellation and inspection. Parallel writers need separate worktrees or exclusive ownership of non-overlapping changes; integrate explicitly and verify conflicts. Reviewer should have independent evidence and preferably read-only access. No mandatory multi-agent complexity for simple tasks.

## 8. Semantic review
![Semantic review](assets/review.png)

Group changes by intent, file, acceptance criterion, plan step or agent. Each group links to actual diff hunks, rationale and verification. Support accept, request revision, open in editor and inspect references/diagnostics using LSP. Acceptance of a group is review metadata, not automatic partial application; dependent hunks must be handled together. Re-review affected groups after changes. Final integration (commit, merge, PR) is an explicit policy-controlled action.

## 9. Evidence-based completion
![Verification dashboard](assets/verification.png)

Map each acceptance criterion to evidence: test run, build, static analysis, diagnostics, manual review or artifact. Capture command, exit status, timestamp, workspace revision and relevant output. Fail-before workflow: create regression test, observe expected failure for the right reason, implement, rerun and pass; distinguish compile errors and unrelated failures. Existing tests must pass or exceptions be explicitly documented. Evidence becomes stale when relevant code changes. Never confuse agent claims with observed results. Use existing testing UI where possible.

## 10. Checkpoints and time travel
![Timeline](assets/timeline.png)

Record objective creation, plan approval, regression baseline, implementation checkpoints, failures, corrections and integration. Inspect snapshot, compare, fork and restore with confirmation. Preserve user changes; use non-destructive snapshots or commits rather than blind reset. External side effects (database/API calls) are not inherently reversible. A fork can compare Spring Retry versus Resilience4j, for example, with independent verification.

## 11. Context Inspector
![Context inspector](assets/context.png)

Expose estimated or provider-reported context usage, source categories, pinned files, instructions, decisions, retrieval provenance and compaction events. Allow pin/unpin and exclude optional context for future requests; never imply removal from prior requests. Protect mandatory policies. Use LSP symbol-aware retrieval when available. Redact secrets and avoid persisting sensitive tool output unnecessarily. Show token and cost estimates with uncertainty and provider-specific limits.

## 12. IDE / ADE / Hybrid perspectives
![Perspectives](assets/perspectives.png)

IDE: file explorer, editor, terminal, diagnostics and tests. ADE: objectives, execution and supervision. Hybrid: source editor alongside active objective and steering. Switching must not restart agent execution or discard tabs, terminals or project state. Take Over pauses agent writes at a safe boundary, grants developer ownership, captures manual changes and invalidates affected evidence; Resume reconciles changes and replans if necessary. All views must clearly identify the active worktree.

## 13. Workflow recipes
Version-controlled engineering workflows, not merely prompt templates:

| Recipe | Stages |
|---|---|
| Bug fix | Reproduce → fail-before → fix → verify |
| Feature | Analyze → design → implement → test → review |
| Refactor | Baseline → references → refactor → verify |
| Security audit | Inspect → identify → remediate → validate |
| Dependency upgrade | Assess → migrate → compile → test |
| Investigation | Explore → trace → analyze → report |
| Coverage improvement | Measure → identify gaps → generate tests → verify |

Proposed repository layout (adapt to existing conventions):

```text
.editora/
  agents/{implementer,reviewer,tester}.yaml
  workflows/{feature,bugfix,refactor}.yaml
  policies/{engineering,permissions}.yaml
  project.yaml
```

Recipes define stages, permitted tools, required artifacts and gates. Validate schema, version and trust before executing repository-provided configuration. Never allow project configuration to silently escalate permissions.

## 14. Additional UX capabilities
Agent Radar (cross-project activity); Focus Mode (actionable events only); Steering Queue (deliver instructions at safe boundaries); Scope Guard (detect out-of-scope changes); Conflict Radar (overlapping objectives); Agent Handoff (provider/model switch with durable context); Objective Templates; Artifact Explorer (plans, reports, diagrams, tests, ADRs); Explain This Change (rationale and evidence); Autonomy Budget (time, tokens, cost, operations); Session Replay (recorded events, not hidden reasoning); Command Palette (create, pause, resume, review, navigate).

## 15. Lifecycle and architecture
![Objective lifecycle](assets/lifecycle.png)

Proposed states: DRAFT, PLANNING, READY, RUNNING, WAITING_FOR_DECISION, PAUSING, PAUSED, VERIFYING, REVIEW_READY, INTEGRATING, COMPLETED, FAILED, CANCELLED. Review revision returns to RUNNING; verification failure may retry or fail; restart recovery reconciles actual processes and workspace before resuming. COMPLETED means integration or explicitly accepted deliverable according to objective policy, not merely an agent report. Investigation objectives need no Git merge. Use explicit transition validation and idempotent commands.

![Runtime architecture](assets/architecture.png)

Suggested domain objects (names illustrative): Objective (id, project, outcome, criteria, policy, status, revision); Plan/PlanStep (dependencies, owner, state); AgentRun (role, provider, session, status); WorkspaceLease (path, branch, base revision, ownership); DecisionRequest/Decision; Artifact; Checkpoint; Evidence (criterion, command, revision, result); ReviewGroup; ObjectiveEvent (sequence, timestamp, correlation id); Budget and PermissionPolicy. Persist durable state separately from transient UI projections. Reuse existing persistence where suitable; do not introduce a new database without justification.

JavaFX: use existing view/controller or MVVM conventions. Keep process I/O, LSP, Git and model calls off the FX application thread; coalesce event updates, marshal UI mutations onto FX thread, use virtualized lists and dispose subscriptions. Agent execution must not be owned by a view controller. Persist event sequence and reconcile interrupted runs. Use bounded queues, cancellation tokens and explicit process termination semantics. Treat repository files and tool output as untrusted data. Require approval for destructive operations, credential access, network or publishing when policy dictates. Worktrees are isolation for source changes, not security sandboxes.

## 16. Delivery roadmap and acceptance gates
| Phase | Scope | Exit gate |
|---|---|---|
| 1 — Foundation | Objective persistence, composer, workspace, plan, perspective switch | Create objective from existing chat; restart restores state; existing IDE behavior unchanged |
| 2 — Autonomy | Background execution, worktrees, decisions, checkpoints, Mission Control | Two isolated objectives run; blocked decision survives restart; pause/resume and cancel are safe |
| 3 — Verification | Semantic review, evidence, fail-before, recipes | Real test output links to criteria and revision; stale evidence invalidates; review revisions work |
| 4 — Orchestration | Roles, model routing, dependencies, context inspector, alternative implementations | Independent agent tasks coordinate safely; budgets and conflicts enforced |

Prioritize reliable single-agent lifecycle over complex orchestration. Add feature flags and migration tests. Measure time to first useful result, developer interruptions per objective, review time, verification coverage, recovery success, and escaped regressions; establish baseline before setting numerical targets.

## 17. Claude Code implementation handoff
1. Read this blueprint and visual assets. Inspect the repository, existing ADE/agent UI, JavaFX conventions, agent runtime, persistence, Git integration, testing, LSP, settings and launch arguments. Identify actual files and classes; do not invent them.
2. Produce a gap analysis mapping existing capabilities to each proposed feature. Identify risks, dependencies, reusable components, incompatible assumptions and open questions. Propose a minimal vertical slice for phase 1 with concrete files and tests. Do not start broad implementation until the developer approves the plan.
3. Preserve existing functionality and user settings. Prefer incremental refactoring and existing abstractions. Add tests for state transitions, persistence, recovery, permission gates, dirty worktrees, cancellation, and FX-thread boundaries. Include UI acceptance recipes.
4. For each approved slice, establish a baseline, add regression tests where applicable, implement, run relevant checks and report actual evidence, changed files, unresolved issues and next steps. Do not claim success for unexecuted tests. Do not commit, push, merge or publish without authorization.

## 18. Design assumptions and non-goals
All screenshots are newly drawn conceptual mockups, not actual Editora screenshots. Sample payment-service data, counts and model labels are illustrative. Dark desktop theme, objective-first navigation, Git isolation and the phase order are recommendations, not confirmed requirements. Existing source code was not inspected for this blueprint. No requirement to replace the editor, force structured forms, introduce multiple agents, or build a new persistence engine. Adapt layouts to Editora's existing design system and accessibility conventions. Use color plus text/icons for state; ensure focus visibility, scalable typography, keyboard navigation and screen-reader labels.
