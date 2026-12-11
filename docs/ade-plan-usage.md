# ADE: plan usage limits

Claude Code Desktop shows how much of the user's Claude plan is used: the current session (a 5-hour window) and the
current week, each with a bar, the share used and when it starts over. The ADE shows the same at the foot of its
sessions sidebar, and warns over the composer when a limit is near or reached. Built 2026-12-11 on `feat/ade`.

## Where the figures come from

The Claude Code CLI already knows them. Every API answer carries `anthropic-ratelimit-unified-*` headers, and
`claude -p --output-format stream-json --verbose` turns them into a `rate_limit_event` line. It writes one with its
first answer and another whenever a window's rounded share, reset time, status or warning threshold moves. Recorded
from Claude Code CLI 2.1.332 on 2026-12-11 (a Max plan that has only a weekly window):

```json
{"type":"rate_limit_event","rate_limit_info":{"status":"allowed","resetsAt":1797138000,"rateLimitType":"seven_day",
 "overageStatus":"rejected","overageDisabledReason":"org_level_disabled","isUsingOverage":false,
 "unifiedWindows":{"seven_day":{"utilization":0.59,"resetsAt":1797138000,"status":"allowed"}}},
 "uuid":"…","session_id":"…"}
```

The CLI's own schema says what each field means:

| Field | Meaning |
|---|---|
| `status`, `rateLimitType`, `utilization`, `resetsAt` (top level) | The window that limits the request now: `allowed`, `allowed_warning` past a warning threshold, `rejected` when requests are refused |
| `unifiedWindows.<id>` | Every window the account has: `five_hour` (the session), `seven_day` (the week, all models), `seven_day_overage_included` (a per-model weekly bucket, present only for accounts whose answers carry it). A window the account lacks is absent |
| `utilization` | The share used, 0–1; past 1 when usage runs on past the cap |
| `resetsAt` | When the window starts over, Unix epoch seconds |
| `status` (per window) | The server's status for that window; `rejected` alone does not mean requests are refused, the top-level status says that |
| `surpassedThreshold` | The highest warning threshold passed, a share (1 once rejected) |
| `overageStatus`, `isUsingOverage` | The account's extra usage, and whether this answer was paid from it |

So Editora makes no request of its own: it reads no OAuth token and calls no usage endpoint (`/usage` in the CLI
calls `/api/oauth/usage`, an internal API). The cost is that nothing is known until a CLI has answered once in this
run of Editora.

## How it is built

- `ClaudeStream` parses `rate_limit_event` into `RateLimit` (its windows in the CLI's order, `complete` when
  `unifiedWindows` came; an older CLI's event gives the limiting window alone). An event with no `status`, or with no
  window at all, is `Ignored`, as the CLI itself drops one it cannot read.
- `ClaudePlanUsage` is one store for the process (`global()`): plan limits are the account's, whichever chat or
  window asked. A complete event replaces every window; a partial one replaces only the limiting window. It is in
  memory only. Listeners are told on the CLI reader's thread.
- `ClaudeCodeAgent` (every agent chat, in the ADE and in the IDE's AI Agent panel) and `ClaudeCliAiClient` (AI
  actions run through `claude -p`) feed it. Tests give the agent a store of their own
  (`ClaudeCodeAgent.server(config, store)`), so no test writes the process's.
- `AdePlanUsage` (ui) is the sidebar's footer, made by `AdeSessions` and put under Show archived
  (`AdeSessionList.setFooter`). It hands each snapshot to the FX thread, and a one-minute tick keeps "resets in" and
  "updated" true. It stops listening when the window closes.

## What it shows

- **Hidden** until the store has a snapshot.
- **Folded** (the default): `▸ Plan usage`, then `Session 34% · Week 59%` on a line of its own (beside the name it did
  not fit the 260 px sidebar), and a thin bar for the window nearest its limit. An account with neither window names the window nearest its limit instead. A window whose reset time has
  passed reads `—`: its old share no longer says anything, and the next answer brings the new one.
- **Unfolded** (click, Enter or Space): a row per window, named as Claude Code's `/usage` names them (**Current
  session**, **Current week (all models)**, **Current week (Sonnet only)**, and **Current week (Fable)** for the
  `seven_day_overage_included` bucket, which the CLI calls the "Fable limit"), each with its bar and "34% used ·
  resets in 2 h 13 min" (a reset more than a day off reads as a weekday and time, "resets Thu 10:00"). Then "Updated
  3 minutes ago, from Claude Code's answers", and the extra usage when the CLI said it (on, off, or in use past the
  plan's limit).
- **Colours.** Past a window's warning threshold its bar and the folded line's figures turn amber, at the limit red
  (`-state-amber`, `-state-red`; ICON-18). Colour is never the only signal (ACC-05): the words say it, and the toggle's
  accessible text reads every window's figure.
- **The composer's warning.** When the window nearest its limit is past a warning threshold, the composer of each side
  that shows a Claude Code session (ACP or CLI, `AdePlanUsage.billsClaudePlan`) shows a line over the field: "⚠ Claude
  plan: 91% of the weekly limit used · resets Thu 10:00", or, at the limit, "⚠ Claude plan: 5-hour limit reached ·
  resets in 1 h 5 min" in red. It names Claude's limit rather than the window's `/usage` title, since "Current
  session" beside an ADE session read as that session's (UI/UX review 2026-12-11, C16), and a Codex or Gemini session
  shows no line. It goes once the window has reset or a newer event says it is under the threshold.

Ranking the window to name first: a refused window, then one past a warning, then the most used; windows already
reset come last.

## Limits and follow-ups

- **Nothing before the first answer.** After a launch the footer stays hidden until any Claude Code chat or AI
  action has answered. Keeping the last snapshot in `ade-state.json` (schema 5) would show it at once, marked with
  its age; left out of this first cut to keep a schema change out of it.
- **Claude Code only.** Other ACP agents (Codex, Gemini, …) send no plan limits, and the footer says nothing about
  them; it shows whenever any Claude Code CLI has answered, whichever agent the chat shown runs. The composer's line
  shows only over a Claude Code session's composer.
- **The IDE's AI Agent panel** feeds the same store but shows nothing yet; a status bar item there could read it too.
- **Per-model weekly windows** other than the overage-included bucket (Opus, Sonnet only) are named if the CLI ever
  lists them in `unifiedWindows`; 2.1.332 lists only `five_hour`, `seven_day` and `seven_day_overage_included`.
- The new catalog keys (`ade.planUsage.*`, 21 in each of the 11 catalogs) are machine-translated and wait for a
  native speaker's review.

## Tests

- `ClaudeStreamTest`: the recorded event, the CLI's order and thresholds, an older CLI's partial event, and the two
  events the CLI drops.
- `ClaudePlanUsageTest`: replacing and merging windows, the headline's ranking, warning and refused, listeners.
- `ClaudeCodeAgentTest.theCliPlanLimitsReachThePlanUsageStore`: a turn of the fake CLI with a `rate_limit_event`
  (`rate-limit.jsonl`, `text.jsonl` with the event added after `init`) fills the agent's store and leaves the turn
  unchanged.
- `AdePlanUsageTest`: names, shares, the countdown and the dated reset, the warning line, extra usage.
- `AdePlanUsageFxTest`: hidden until an event, folded and unfolded text, red at the limit, the composers' warning,
  nothing heard after the window closes; the composer's warning line and its red.
