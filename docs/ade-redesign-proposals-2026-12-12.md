# ADE redesign proposals

Date: 2026-12-12. Base: `feat/ade` at `769ff3b8e`. Status: accepted 2026-12-12 — adl took all six recommendations (D1–D6) and asked for all four phases to be built
as PRs against `feat/ade`.
Living copy with mock-ups: the "ADE redesign proposals" artifact (claude.ai, private to adl).

## Summary

The ADE now does nearly everything Claude Code Desktop does. It does not yet look or flow like a product built for
agents: every region is a stack of stock form controls, the transcript reads like a log, and a permission request
takes over half the transcript. Twelve proposals, in four phases, fix the look first and then the core loop of
ask → watch → decide → review → ship.

**Start with Phase 1:** an ADE visual system (P1) and the decision dock (P3). Together they change how every screen
feels, and every later proposal builds on them.

![Mock-up of the redesigned ADE window, light](images/ade-redesign-2026-12-12/mockup-light.png)

![Mock-up of the redesigned ADE window, dark](images/ade-redesign-2026-12-12/mockup-dark.png)

The mock-up uses the Caret & Ink tokens of the Editora UI Kit and a sample session. The side pane is closed: the
rail's badges say what is inside (one file to review, two problems, an app running). The decision dock sits on top of
the composer.

## What is wrong today

From the walk shots of [ade-uiux-review-2026-12-11.md](ade-uiux-review-2026-12-11.md) and the session-indicator
shots of 2026-12-12. Correctness and traps are fixed (F1–F8, G1–G20 in
[ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md)); what is left is how the window looks and flows. Some small
details in the shots below have changed since; the findings stand.

![Today: one finished turn](images/ade-uiux-review-2026-12-11/02-first-turn.png)

![Today: a permission request](images/ade-uiux-review-2026-12-11/07-subagent-permission.png)

- **It looks like a settings form.** Boxes inside boxes (the session list has its own border inside the sidebar; the
  Diff pane is a bordered box in a pane), text buttons everywhere, dropdown buttons for model and mode. 333 `.ade-`
  rules live inside the 8,642-line `app.css`.
- **The transcript is a log, not a conversation.** Every tool call is a full card at the same weight as the answer.
  The answer has no stronger place than `Read Foo.java`, and a turn ends with two summaries of the same change (the
  "1 file changed" line and the Done card).
- **Decisions interrupt and then scroll away.** Permission, question and plan-approval cards render inline at full
  width (about 300 px for four stacked buttons, a link and two lines of hints). Once more output arrives, what blocks
  the agent is off screen and the status bar says "answer in the transcript".
- **Space goes to empty panes.** At first launch the right pane says "No session is open" across 40 % of the window.
  The stripe has nine unlabelled icons with no counts, so nothing says which pane has news.
- **The sidebar spends its line on the wrong facts.** Titles are cut at about 25 characters, the second line repeats
  "just now · Claude Code" on every row, and the status glyphs sit at the far right.
- **Shipping is a scavenger hunt.** Review, Branch ▾, the Diff scopes, Send Comments, Mark as Reviewed, the PR pane
  and Ready to merge are spread over the header, a 450 px pane and the stripe, with no sense of where the session is
  on the way to merged.

## Phase 1: foundation

### P1 — An ADE visual system: one surface per region (M)

**Problem.** Regions are separated by borders and boxes, not tone; buttons are text; spacing varies by class.

**Change.** Regions separated by surface tone only: sidebar and rail on Porcelain, transcript on paper, no inner list
borders. A 4/8 px spacing grid; a four-step type scale (12 meta, 13.5 UI, 14.5 transcript, 15 title); 8 px radii;
icon buttons with tooltips and chord chips for toolbar actions; periwinkle reserved for keys, as in the UI Kit. The
ADE rules move out of `app.css` into a new `ade.css` built only on the theme's `-color-*` tokens, so every bundled
theme still works.

**Touches.** `app.css` → `ade.css`, `AdeChrome`, `AdeSessionList`, `AdeDiffPane`, `AdePaneHost`, `AdeEmptyStates`.

### P3 — The decision dock (M)

**Problem.** What blocks the agent scrolls away and costs 300 px of transcript.

**Change.** Permission, question (G2) and plan-approval cards dock on top of the composer, joined to it, until
answered. One row: primary **Allow once** (Enter), an **Allow…** menu (this session; always in this project),
**Reject**, and "reject with a reason" typed in the composer itself. With several waiting the dock shows "1 of 3"
and ↑/↓ step through them. The transcript keeps a one-line record ("Allowed `mvn test` once · 14:02"). Ctrl+Alt+Y and
Ctrl+Alt+X keep working from any window.

**Touches.** `AdePlanApproval`, `AdeProposalCard`, the permission card in `AdeTurnCards`, `AdeComposer`,
`AdeAttention`.

### P9 — One header, not three rows of chrome (S)

**Problem.** The title bar (menus, ADE Alpha, project · title, a large Show IDE window button), the session header
(project, base → branch link, Review, Branch ▾) and the status bar all repeat the session.

**Change.** The HeaderBar keeps the menu bar (WIN-03) and the window buttons; Show IDE window becomes an icon with its
chord. The session header becomes the one place for the session: editable title, a breadcrumb chip (project · branch
← base; click for branch actions), a state pill with the live timer, the usage ring, **Review** with a count, and ⋯.
The status bar stays as the echo area (WIN-01) but stops repeating what the header shows.

**Touches.** `AdeChrome`, `AdeSessionHeader`, `AdeHeaderActions`, `AdePlanUsage`.

## Phase 2: core loop

### P2 — Turns, not logs (L)

**Change.** Each turn has three parts:

1. The **prompt**, as a quiet bubble.
2. The **work**, as one collapsible line. While running it is a live ticker of the current step ("Editing README.md ·
   0:07"); when done it reads "Worked 41 s · read 3 files · ran mvn test · edited 1 file" and expands to today's
   cards, subagents nested.
3. The **answer**, in a readable 620–720 px column.

Then one footer: changed-file chips (each opens the Diff on that turn — round-2 idea 7), Review, Undo, time and Copy.
The footer replaces both the "N files changed" line and the Done card.

**Touches.** `AdeTranscript`, `AdeTranscriptEntry`, `AdeTurnCards`, `AdeTurnActions`, `AdeFoldedText`. Must keep the
stream-performance work of #2358.

### P4 — A composer card (M)

**Change.** One rounded card: the text area, then a bar of chips inside it — add (files, images, issues), agent,
model, mode, effort (G10) — a context ring, and one round button that is Send, Stop while working, and Queue when
typed during a turn. Queued messages sit above it as small rows (Send now · Edit · Remove). A shorter placeholder; the
Enter / Shift+Enter hint moves to the tooltip.

**Touches.** `AdeComposer`, `AdeChoiceChip`, `AdeMentions`, `AdeAgentChoices`.

### P5 — The start screen is a composer (M)

**Change.** Replace "No session open" and the New session dialog with an inline start screen: a large composer ("What
should the agent do?") with project, branch, worktree and agent chips, so starting a session is typing. Below it:
Needs you, recent sessions, and "Start from an issue or PR" (round-2 idea 10). Ctrl+Shift+N brings it back from
anywhere. The dialog stays as the keyboard-only full form.

**Touches.** `AdeEmptyStates`, `AdeNewSessionDialog`, `AdeFirstRun`, `AdeChatLifecycle` (keep the V1 focus fix).

## Phase 3: navigate and ship

### P6 — Sidebar rows that carry the state (M)

**Change.** The status glyph first (working, needs you, done, failed, PR state); the title up to two lines instead of
a 25-character cut; a meta line that changes with state — branch, +/− and elapsed while working, PR number and checks
once there is one. The agent name only when the sessions use more than one agent. Hover actions (archive, pin,
rename); the Active / Archived switch at the top (UI/UX decision 5); project colour dots on group headers.

**Touches.** `AdeSessionList`, `AdeRowIndicators`, `AdeRowMarks`, `AdeSessionFolders`.

### P7 — A side pane that earns its space (M)

**Change.** Closed by default; the rail shows badges (files to review, problems, running app, PR checks) and pane
names on hover. A pane opens on click or chord and remembers its width per session. Empty panes offer the next action
("Run tests", "Open a URL") instead of a sentence. Below 1,100 px the pane slides over the transcript instead of
squeezing it. Plan and Tasks merge (UI/UX decision 3).

**Touches.** `AdePanes`, `AdePaneHost`, `AdePane`, `AdeSplitView`, each pane's empty state.

### P8 — Review mode and a ship track (L)

**Problem.** Reviewing happens in a 450 px pane with horizontal scrolling; commit, push and PR live elsewhere.

**Change.** **Review** opens a full-window review: files on the left; a wide diff with Keep / Undo per hunk and
inline comments; on the right the agent's summary, "Send N comments to the agent", an agent-drafted commit message,
then Push and Open PR. The session header shows a ship track — Working · Review · Committed · PR open · Merged — so
the state is visible at a glance. Esc returns to the transcript. Later, an AI review pass (round-2 idea 9) lands as
comments in this view.

**Touches.** `AdeDiffPane`, `AdeHunks`, `AdeReviewComments`, `AdeReviewed`, `AdeCommit`, `AdeOpenPr`,
`AdeReadyToMerge`, `AdeSessionHeader`.

### P10 — Jump anywhere with Ctrl+K (M)

**Change.** The window's Command Palette gains sessions, projects and transcript text, ranked together: type to jump
to a session, run an action, or find where an agent said something across all sessions (round-2 idea 6).

**Touches.** the `CommandPalette` sources in `AdeController`, `AdeSessionRecords`, `AdeTranscriptLog`.

## Phase 4: polish

### P11 — Liveness you can feel (S)

A spinning glyph and elapsed time on working rows, a shimmer on the live step, a soft fade-in for streamed text, and a
brief highlight when a pane's badge changes. All off under reduced motion and Pauta's animation setting; no layout
shift while streaming.

### P12 — Density and reading width (S)

Comfortable or Compact density for the sidebar and transcript, a transcript text size independent of UI zoom, and a
reading-width setting (narrow, wide, full). Defaults: Comfortable, 14.5 px, narrow.

Built 2026-12-13 ([ade-ui-design.md](ade-ui-design.md#density-and-reading-width)): Density (Comfortable, Compact) and
Reading width (Narrow 600, Normal 720, Wide 960, Full), the column following the UI zoom. Two changes from the
proposal: the default width is Normal, P2's 720 px column, so the window looks as it did; and the transcript's text
size still follows the UI zoom (no separate size), which keeps one zoom for the whole window.

## Plan

Rough sizes: S ≈ 2 days, M ≈ 1 week, L ≈ 2 weeks. One PR per proposal against `feat/ade`, each with its Fx layout
tests and fresh guide shots.

| Phase | Proposals | Rough length |
| --- | --- | --- |
| 1 Foundation | P1 visual system, P3 decision dock, P9 one header | 2 weeks |
| 2 Core loop | P2 turns, P4 composer, P5 start screen | 2.5 weeks |
| 3 Navigate & ship | P6 sidebar, P7 side pane, P8 review mode, P10 jump | 3 weeks |
| 4 Polish | P11 liveness, P12 density, guide re-shoot in 11 languages | 1 week |

P1 goes first and alone: it moves the stylesheet everything else edits. After it, P3, P9 and the Phase 2 items touch
different classes and can run in parallel worktrees.

## Decisions

adl accepted all six recommendations on 2026-12-12.

| # | Question | Decision |
| --- | --- | --- |
| D1 | Is a finished turn's work collapsed by default? | **Yes.** Collapsed once done; live ticker while running; a setting to always expand. |
| D2 | Do decisions dock above the composer, or stay inline? | **Dock.** A one-line record stays inline for history. |
| D3 | Does the side pane open by itself on the first file change? | **No.** A badge on the rail only; it opens when asked. |
| D4 | Review as a full-window mode, or a wider pane? | **Full-window mode**, Esc back; the Diff pane stays for glances. |
| D5 | Should the IDE agent panel adopt P2 turns and the P4 composer (shared cells)? | **Yes, after the ADE ships them**, in one follow-up PR on master. |
| D6 | Before or after the `feat/ade` → master merge? | **Phases 1–2 before**, so the guide's shots are taken once; 3–4 after. |

## Costs and constraints

- **Pauta 6.2.** Keep the menu bar in the HeaderBar (WIN-03), the hideable echo area (WIN-01), command rows with
  chords (MENU-02), and every action reachable by keyboard. Re-run the
  [ADE Pauta audit](ade-pauta-audit-2026-12.md) after Phase 1 and after Phase 3.
- **Performance.** P2 groups cards while streaming: A/B the transcript stream against the #2358 numbers; more than
  10 % worse is fixed or justified before merge.
- **Tests.** Layout Fx tests (`AdeTranscriptUiuxFxTest`, `AdePermissionCardFxTest`, `AdeSidebarRowsFxTest`,
  `AdeControllerLayoutTest` and others) change with each proposal; each change keeps a test that fails before it.
- **Translation.** New strings in all 11 catalogs; the start screen and the dock add about 30 keys.
- **Themes.** `ade.css` uses only theme tokens; check it against Editora light and dark, Primer and High contrast.
- **Docs.** [ade-ui-design.md](ade-ui-design.md) is rewritten in Phase 1; the guide's screenshots are retaken once,
  in Phase 4.

## Sources

[ade-uiux-review-2026-12-11.md](ade-uiux-review-2026-12-11.md) and its shots, [ade-ui-design.md](ade-ui-design.md),
[ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md),
[ade-ux-comparison-round2-2026-12-12.md](ade-ux-comparison-round2-2026-12-12.md),
[ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md), [ade-pauta-audit-2026-12.md](ade-pauta-audit-2026-12.md),
the Editora UI Kit (Caret & Ink tokens), and the `com.editora.ade` sources at `769ff3b8e`.
