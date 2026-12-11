# ADE → master readiness review, 2026-12-11

`feat/ade` holds about 470 commits of the ADE, the agent sessions window, built since 2026-12-08 ([ADR 0023](decisions/0023-ade-window-profile.md),
[ade-plan.md](ade-plan.md)). This review asks what has to be true before it merges into `master`, and checks each item.
It fixes what is small (each fix in a pull request against `feat/ade`, with a regression test) and lists the rest with a
size and a proposed owner. The last section is the draft body of the `feat/ade` → `master` pull request, for adl.

Reviewed: `origin/feat/ade` at `6e61f2b9a` (after #2287, #2289, #2290), merged with `origin/master` at `2966b8a7e`
(after #2276, #2277, #2282) on branch `merge/master-into-ade-2026-12-11b`.

## Summary

| Area | Verdict | Where |
| --- | --- | --- |
| Master merged in | Done (#2297), CHANGELOG only conflicted; guards, `ArchitectureTest`, `StackedJavadocTest` and the 679-test ADE set pass | [Merge](#1-master-merged-into-feat-ade) |
| Gating | Visible to everyone, labelled Alpha; no switch. **Decision for adl** (D1) | [Gating](#2-how-the-ade-is-gated) |
| IDE-only start loads no ADE classes | Holds (`AdeClassesNotLoadedTest`) | [Classes](#3-an-ide-only-start-loads-no-ade-classes) |
| Settings and stores | All migrations additive (settings 208 → 215, `ade-state.json` 1 → 4, the session catalog 1 → 2). **One gap fixed**: chats made in 0.31.0 after a downgrade never came back | [Migrations](#4-settings-and-store-migrations-and-a-downgrade-to-0310) |
| Plugin API | Unchanged | [Plugin API](#5-plugin-api) |
| Catalogs | All 1,074 new keys in all 11 catalogs. **Fixed**: 9 strings off the master register (German "du", European Portuguese) | [Catalogs](#6-message-catalogs) |
| Docs and user guide | Complete; the guide's ADE page is in all eleven languages (#2296) | [Docs](#7-docs-and-the-user-guide) |
| CHANGELOG | **Rewritten**: 32 ADE entries became one "ADE window (alpha)" entry and one IDE entry | [CHANGELOG](#8-the-changelog) |
| Licences and NOTICE | No new dependency, no bundled third-party file | [Licences](#9-licences-and-notice) |
| Platforms | Linux and Windows checked by hand; macOS by CI only (the Mac is unreachable). With the section 13 fixes, the Windows suites pass; macOS's last two failures are fixed (#2323, #2325) | [Platforms](#10-test-lanes-linux-windows-macos) |
| Correctness skim | 22 findings in code no reviewer had read (0 High, 8 Medium, 14 Low). **2 Medium fixed** (Stop could end the wrong process) | [Skim](#11-correctness-skim-of-the-unreviewed-areas) |
| Performance vs master | No user-visible regression on CI. One metric over 10 % pooled: peak heap *used* while a 20 MB file opens, +14 %, from G1's timing (same allocation, same retained heap); justified, for adl to accept. Startup unmeasurable here (load ~30) | [Performance](#12-performance-feat-ade-vs-master) |
| Full CI | First run: 7 failure groups and 3 flakes, all fixed and merged except F1. Second run, with the fixes: Windows and macOS pure tests pass. Its three new failures are fixed and merged: a js-debug regression (no frames at any JavaScript stop, #2322), one more test leak (#2323) and F1 (#2325). Open on `feat/ade`: browser coverage under its floor (section 13, D7) | [Full CI](#13-full-ci) |

## 1. Master merged into feat/ade

PR #2297 (`merge/master-into-ade-2026-12-11b` → `feat/ade`), the same way #2272 did it. It brings three master PRs:
#2277 (Go to Symbol in Workspace asks for its seed once), #2282 (Add actuator's answer stays) and #2276 (Find in
Files' focus re-ask), the last of which landed during the review. `feat/ade` itself moved on (#2287, #2289) and was
merged back in. The only conflict, both times, was `CHANGELOG.md`: both sides appended to Unreleased → Fixed, and
both were kept.

Checked on the merge: the guard group (191 tests, 0 failures), `ArchitectureTest`, `StackedJavadocTest`,
`AdeClassesNotLoadedTest`, and every `Ade*Test` / `Ade*FxTest` (679 tests, 0 failures, 1 skipped).

## 2. How the ADE is gated

On master the ADE is **visible to everyone and labelled Alpha**, with no switch to hide it:

- **Window → Open ADE** (`window.openAde`, Ctrl+Alt+A, ⌘⌥A, `C-x 5 a`) is in every IDE window's Window menu and the
  Command Palette.
- `editora --ade [--project DIR]` opens it from the command line.
- **Settings → Workspace → Start with** (`startWith`, default `ide`) can open it at launch.
- The window's header shows an **Alpha** pill (`ade.alpha.accessible`: "an early version, with rough edges").
- A session needs AI and the AI Agent on. Both are off in a fresh config, so a new user's first ADE screen is the
  **Turn on AI** card, which turns them on in place and says what the agent sends where.

Nothing of the ADE runs until it is opened (section 3), so the cost to someone who never opens it is the menu row.

**D1 (adl):** [ade-plan.md](ade-plan.md) says the ADE is "Not in the next release". Merged as it is, the next
release ships it, as an alpha. If it should not ship yet, the smallest gate is a hidden setting (`adeEnabled`, off)
that removes `window.openAde` from the menu and palette, makes `--ade` and Start with fall back to the IDE with an
echo-area line, and is turned on by `--ade` in a dev build. Size S (a day with tests and 11 catalogs). Recommendation:
ship it as Alpha, as Plugins and Remote ship as Beta; the label and the Turn on AI card already set expectations.

## 3. An IDE-only start loads no ADE classes

`AdeClassesNotLoadedTest` starts the editor in a child JVM with `-Xlog:class+load`, lets it show its first window
and exit, and fails when a class of `com.editora.ade`, `ui.AdeWindow*`, `session.SessionCatalogs`,
`com.editora.browser` or the Running section loaded, or when `ade-state.json` was touched. It passes on the merge.

The rule that makes it hold is in [subsystems/ade.md](subsystems/ade.md#no-package-cycles): only `ui.AdeWindows`
names the ADE window's types where the verifier would load them, and `WindowManager` makes `AdeWindows` the first
time an ADE window is asked for.

What it does not cover: the other `ui.Ade*` classes (`AdeSessions`, `AdeTranscript`, …) and the shared session code
(`TranscriptModel`, `AgentSession`), which the IDE's agent panel uses too. Section 12's startup numbers measure the
whole of it.

## 4. Settings and store migrations, and a downgrade to 0.31.0

adl's rule: data survives releases, both ways. Every store the ADE adds or changes:

| Store | master / 0.31.0 | feat/ade | Steps | A downgrade to 0.31.0 |
| --- | --- | --- | --- | --- |
| `settings.json` | 208 | 215 | 7 additive steps, each an identity migration: `startWith`, `agentAllowRules`, `typescriptMaxMemory`, the ADE sidebar and notification keys, start modes and models, `agentPreferEditoraTools`, `adeBrowserProgram` | 0.31.0 sees a newer file, keeps it as `settings.json.v215.bak` and starts from defaults; coming back restores it if 0.31.0 changed nothing, else keeps both and says so (`ConfigMigrations`, the same for every settings bump) |
| `ade-state.json` | — | 4 | 1 → 4, additive | 0.31.0 does not know the file and leaves it alone |
| `sessions/index.json` (the catalog) | — | 2 | 1 → 2 (S1, #2287): parent links | 0.31.0 does not know the file; an older `feat/ade` build keeps `index.json.v2.bak` and S1 restores the links from it |
| `sessions/<id>.jsonl` (transcript logs) | — | new | — | left alone |
| `agent-sessions.json` (the IDE's old chat list) | read and written | written as a mirror, read once into the catalog | — | 0.31.0 reads it as before |
| `agent-chats/` (the Editora Agent's chats) | as master | unchanged | — | — |

**Gap found and fixed (PR #2299):** the catalog imported `agent-sessions.json`
once. Go to 0.31.0, start or use chats there, come back: those chats were in `agent-sessions.json` but never reached
the catalog, so neither the IDE's Chats list nor the ADE showed them. They were on disk, but lost to the user. And the
ADE renamed and deleted chats in the catalog only, so after a downgrade 0.31.0 offered ADE-deleted chats under their
old names. Now:

- On each open, the catalog also brings in the mirror's entries stamped after the index was last written: a chat an
  older build made or used since (`SessionCatalog.importLegacy`). A chat deleted here and not used since stays
  deleted, and nothing is rewritten when nothing is new.
- The ADE's Rename and Delete update the mirror too, as the IDE's always did.
- Tests: `SessionCatalogMigrationTest.aChatAnOlderBuildMadeAfterTheImportComesInWhenThisBuildRunsAgain`,
  `aMirrorWrittenAfterTheIndexAddsNothingAndRewritesNothing`, and `AdeSessionsFxTest`'s rename and delete check the
  mirror. The first and the last fail without the fix.

Left as it is (Low): a rename made in 0.31.0 of a chat the catalog already has does not come back (the catalog's
title wins); the settings file a downgrade sets aside is the general mechanism, not an ADE one.

## 5. Plugin API

`git diff origin/master...feat/ade -- src/main/java/com/editora/plugin src/test/resources/com/editora/plugin/plugin-api.txt`
is empty: `Plugin`, `PluginContext`, `ActiveEditor`, `ToolWindowSide` and `PluginApi.VERSION` are unchanged, so
every installed plugin keeps working (adl's "plugins survive releases" rule). `module-info.java` gains only the
`uses`/`provides` pair for `ui.AdeWindowOpener` and the new packages' exports to tests.

## 6. Message catalogs

- 1,074 keys are new against master (982 at the first count; S3, A2 and the palette switches added the rest). Every one is in all 11 catalogs (`MessagesTest`, a guard, checks the key sets;
  a script compared them again). The values identical to English are proper nouns and loanwords (`Diff`, `Plan`,
  `Terminal`, `ms`, the window title pattern).
- **Fixed in the readiness PR:** master moved German to "Sie" and Portuguese to Brazilian before most ADE strings were
  written, and five strayed: `ade.sessions.dot.unread`, `ade.sessions.dot.needs_you` and
  `ade.back.changedSinceAsked` said du/dich; `command.ade.run.showAppLog.desc` and `ade.ai.off.body` said
  ficheiro(s), fornecedor and used «»; `ade.queue.held` also used «». `AdeCatalogToneTest` (guard) now keeps the ADE's
  strings in register; prompts Editora sends to the agent on your behalf (`*Prompt`, `*.agent.*`) are left out.
- The ru/zh/hi strings were machine-translated at the first master merge (#2242) and have had no native review; nor
  have nl and pl. That is true of master's own nl/pl/ru/zh/hi catalogs, and listed for adl, not fixed here.

## 7. Docs and the user guide

- Contributor docs: [subsystems/ade.md](subsystems/ade.md) is the entry point and links every `docs/ade-*.md`;
  [docs/README.md](README.md) lists it and [ade-plan.md](ade-plan.md). ADR [0023](decisions/0023-ade-window-profile.md).
- User guide: [user-docs/guide/ade.md](../user-docs/guide/ade.md) (one page, linked from Introduction and AI), in the
  guide's ten other languages since #2296 (machine translations, like the rest of the guide's).
- **At merge time** (not before, or they would be false): `subsystems/ade.md` "Status: alpha, built on the
  `feat/ade` integration branch, not yet merged into `master`" and `ade-plan.md`'s status line become "on master since
  <date>". They are in the draft PR body's checklist below.

## 8. The CHANGELOG

Unreleased had 32 ADE entries: a 78-line "ADE window (alpha)" entry, eleven more Added entries, three refactor notes
and a schema note under Changed, and fifteen Fixed entries for behaviour no release ever had. Release notes are read by
users of 0.31.0, for whom none of those "fixes" exist. The readiness PR replaces them with one **ADE window (alpha)**
entry, a short paragraph and nine sub-bullets (opening it, sessions, the transcript, the composer, side panes,
worktrees and the ways back, agents and tools, the chrome), and two IDE entries for what the IDE's own users see from
this work: **The agent panel colours code** and **Stop while the agent starts stops the turn**. The LSP entries under
Changed (heavy servers wait their turn, the shared Java index, G1 for jdtls) are kept: they change the IDE.

In-flight PRs that add an ADE entry should add to that story's sub-bullets instead.

## 9. Licences and NOTICE

`pom.xml` adds no dependency (the diff is a test system property and a coverage rule for `com.editora.browser`). No
font, icon, grammar or other third-party file is added under `src/main/resources`; the only new resource is
`META-INF/services/com.editora.ui.AdeWindowOpener`. The browser engine drives the user's own installed browser and
ships none of it. The licence guards in the guard group pass. Nothing to add to NOTICE.

## 10. Test lanes: Linux, Windows, macOS

| Platform | CI | By hand |
| --- | --- | --- |
| Linux | `ci.yml` runs on every PR into `feat/ade` (the six shards, coverage, fail-before) | Re-check of everything merged 2026-12-10/11 at `360ef2a11` ([ade-recheck-linux-2026-12-11.md](ade-recheck-linux-2026-12-11.md)) |
| Windows | `full-tests.yml`'s pure suite and `windows-fx` slice; five ADE FX classes are tagged `windows-fx` | Smoke at `5e06e3aae` ([ade-smoke-windows-2026-12-11.md](ade-smoke-windows-2026-12-11.md)); F6, a white window, is open |
| macOS | `full-tests.yml`'s pure and FX suites | **None.** The Mac is unreachable today (its mDNS name does not resolve). Gap: the menu in the system menu bar, keep-awake through IOKit, `lsof` in the Running section, the Chromium watchdog, ⌘ chords |

**Full tests never ran on `feat/ade`.** `full-tests.yml` triggers on a `full-ci`-labelled pull request into `master`
only, so no `feat/ade` PR ever ran the Windows and macOS suites; the daily run tests master. This review dispatched
it on the readiness branch (section 13). Before the master PR merges, its own `full-ci` label runs it again.

## 11. Correctness skim of the unreviewed areas

Reviewed already, and not repeated: [ade-review-2026-12.md](ade-review-2026-12.md) (2026-12-08, the core),
[ade-review-2026-12-round2.md](ade-review-2026-12-round2.md) (2026-12-09), [ade-full-review-2026-12-10.md](ade-full-review-2026-12-10.md)
(at `98617fa82`: features, UX and code; its fix pass B1–B18 merged), the Pauta audit, the Linux re-check and the
Windows smoke of 2026-12-11. The PRs merged after `98617fa82` that only their authors had read are the riskiest:
the browser engine (#2278), the Running section and keep-awake (#2270), Editora's tools in ADE chats (#2275),
subagents A1 (#2288) and the sidebar indicators (#2286). Each finding was confirmed by reading its code path unless it
says otherwise.

### Fixed here

| Id | Severity | Finding | PR |
| --- | --- | --- | --- |
| R1 | Medium (High on Windows) | The Running section's **Stop** found the process by id again after its question, so an id given to a new process since the scan (seconds on Windows) was ended, with what it started | #2302: the scan keeps each app's start time; Stop refuses a process that started at another time |
| R2 | Medium | A program that launched Editora (a notebook server in the chat's folder, say) could be listed and stopped, and the stop's walk then ended Editora's own language servers, agents and terminals | Same PR: Editora and what launched it are not listed and never stopped, so a stop's walk can no longer reach Editora's own process tree |

### Listed, with an owner

| Id | Severity | Finding | Size | Owner |
| --- | --- | --- | --- | --- |
| T1 | Medium | Edits a chat makes through Editora's `edit_buffer` / `replace_buffer` never reach its change sets: the turn summary's Review, Undo All and Keep and the Diff pane miss them | M | ADE tools (#2275's owner) |
| T2 | Medium | One windowless MCP bridge and served-text record per folder for all its chats: chat A's stale `replace_buffer` passes the stale-read check after chat B's edit, and B's change is lost (Local History keeps it) | M | ADE tools |
| B-F1 | Medium (High on a shared machine) | The browser's debugging port is reachable by other local accounts, which can also write files through downloads | — | Fixed by the in-flight `--remote-debugging-pipe` PR (D7) |
| B-F2 | Medium | A browser restart within about a second can meet the dying one holding the profile lock | S | Browser sessions (B4) |
| B-F3 | Medium | Ubuntu's snap Chromium is picked, and cannot reach the profile under `~/.editora` | S | Browser sessions |
| R3 | Medium (cost, unmeasured) | On macOS the Running section runs `lsof` twice every 3 s while the Run pane shows | S–M | Running section owner, with the Mac check |
| B-F4 | Low (Medium once the Preview pane calls it on FX) | `ChatBrowsers.running()` / `touch()` wait on locks held through a minute-long start | S | Browser sessions |
| T3 | Low | A failed agent start keeps the folder's services leased until the chat closes | S | ADE tools |
| T4 | Low | An MCP server started for the ADE outlives it when an IDE window in Simple mode stays open | S | ADE tools |
| T5 | Low | A chat in a private folder gets Editora's server without `--root`: `read_buffer` with no path reads the IDE window's active buffer | S | ADE tools |
| T6 | Low (unconfirmed) | A late subagent update after dispose can revive a run and block idle release forever | S | Subagents (A2's owner) |
| R4 | Low | The Linux scan reads Editora's own helpers' file descriptors (jdtls: thousands) every 3 s | S | Running section |
| R5 | Low | A stale IDE row's Stop ends the window's current run | S | Running section |
| R6 | Low | **Stop App** with no row focused acts on the first row | S | Running section |
| R7 | Low | The Linux keep-awake lock also blocks a suspend the user asks for; macOS does not | S (decide, document) | adl |
| R8 | Low (unconfirmed) | A localised `netstat` with a two-word state drops every Windows row | S | Running section |
| B-F5 | Low | On Windows a crash leaves headless Chrome running until the next start | — | Fixed by the pipe PR |
| B-F6–F8 | Low | Popup targets never closed; a tab made for a chat that just ended; `onExit` has no remover | S | Browser sessions |

Found sound, among others: no command-line injection into the browser, web pages cannot reach its socket, its
profile is private; agent writes stay in the folder (real paths), go through the stale-read check and Local History;
trust is checked before tools are offered; the scan never runs on the FX thread and stops when the pane hides;
keep-awake is released on every path and dies with the process; the settings steps 213 → 215 keep every choice.

The full reports are in the session notes (`ade-master-readiness/review-*.md`).

## 12. Performance: feat/ade vs master

adl's rule: anything more than 10 % worse is fixed or justified. Both sides are the same commit pair: `master` at
`2966b8a7e` against `master` + `feat/ade` (the merge in #2297).

### Method

- **Primary signal: CI.** `perf-nightly.yml`, dispatched with `baseline=origin/master`, runs `scripts/perf-ab.sh` on a
  GitHub runner of its own: both trees built there, 3 reps a side, interleaved, `-Xms2g` for `find` and a settle
  before each idle measure (the #1860 lessons). Run 48822662639 on the readiness branch covers every default mode;
  run 48823209589 on `perf/ade-probe-agent-heap` covers the two modes added for this review. A mode flagged there is
  re-run alone before it counts.
- **Second signal: this machine.** The same script, 5 reps a side, interleaved new/base, 4 cores pinned. The machine
  is shared (load 25–36 from about eight sessions' builds) and the exclusive measure lock never got a gap, so these
  ran under the shared lock: **noisy**. Where the two signals disagree, CI wins.
- **New probe modes** (`src/perf/java/com/editora/ui/PerfProbe.java`, branch `perf/ade-probe-agent-heap`):
  - `agent N` opens the IDE's AI Agent panel (`agent.open_ms`), then streams one turn of N chunks, 5 ms apart, from a
    scripted ACP agent run as a child JVM. It reports FX time, CPU and allocation per 100 chunks, frames, the longest
    stall, and the overrun past the paced 1 s.
  - `heap` reports the live heap 8 s after the window shows.
- **Startup.** The packaged app images of both sides (`mvn clean -Pdist -Djpackage.type=APP_IMAGE package`, AOT cache
  trained as in a release), `scripts/measure-startup.sh` on a private Xvfb display, 9 rounds interleaved, opening one
  file with `--no-session`. "Cold" is a fresh config directory (a first launch); "warm" reuses the config the earlier
  runs wrote. The OS page cache is not dropped (that needs root).
- **Package size.** The same two app images.

### Results

Medians; lower is better; "spread" is the larger side's (max − min) / median. ▲ = worse by more than 10 % and more
than the spread.

**CI (primary).** Run 48822662639 (every default mode) and run 48823209589 (agent, heap), 3 reps a side:

| Area | Metric | master | master + ADE | Change | Spread |
| --- | --- | ---: | ---: | ---: | ---: |
| Typing (2,000 keys) | FX ms per key | 12.6 | 12.5 | −1 % | 4 % |
| | dispatch µs | 5,309 | 5,493 | +3 % | 10 % |
| | newline FX ms | 10.7 | 9.42 | −12 % | 31 % |
| Scrolling (20,000 lines) | FX ms per step | 13.2 | 13.1 | −1 % | 4 % |
| | jump FX ms | 57.8 | 57.1 | −1 % | 7 % |
| Big file (20 MB) | loaded ms | 3,481 | 3,278 | −6 % | 13 % |
| | FX busy ms | 1,824 | 1,986 | +9 % | 9 % |
| | **peak heap MB** | 611 | 772 | **+26 % ▲**, see below | 21 % |
| | retained heap MB | 243 | 243 | 0 % | 0 % |
| Highlighting (79,000 lines) | load settle ms | 8,069 | 8,141 | +1 % | 7 % |
| | edit in the middle, CPU ms | 810 | 1,120 | +38 % (in spread) | 53 % |
| | top edits, FX ms per edit | 11.0 | 11.3 | +3 % | 4 % |
| Agent panel | open ms | 223 | 215 | −4 % | 39 % |
| | FX ms per 100 chunks | 219 | 224 | +2 % | 20 % |
| | CPU ms per 100 chunks | 1,225 | 1,300 | +6 % | 23 % |
| | turn overrun ms | 90.0 | 97.7 | +9 % | 33 % |
| | longest stall ms | 55.4 | 45.4 | −18 % | 66 % |
| Heap | live after start MB | 82.4 | 83.0 | +1 % | 0 % |
| Idle | CPU % of a core | 6.00 | 5.95 | −1 % | 3 % |
| Memory | heap after 3 open/close cycles MB | 98.3 | 99.0 | +1 % | 1 % |
| Find, save, window build | all metrics | | | −3 … +8 % | |

The run's other metrics are within +3 % or better, except save CPU (+8 %, spread 32 %) and
`bare-2000.control_scroll_fx_ms_per_step` (0.01 → 0.03 ms: +0.02 ms absolute, in spread).

**The flagged mode, re-run.** Per the workflow's own advice, the flagged modes ran twice more on CI (runs 48830442551
and 48834022521, `open:20 hl:79000`), and the 9 reps a side were pooled from the runs' `metrics.tsv` artifacts:

| Metric | Run 1 | Re-run 1 | Re-run 2 | Pooled median, 9 reps | One-sided rank test |
| --- | ---: | ---: | ---: | ---: | ---: |
| `open-20mb.peak_heap_mb` | +26 % ▲ | +15 % (in spread) | +0 % | 635 → 723 MB, **+14 %** | p ≈ 0.03 |
| `open-20mb.retained_heap_mb` | 0 % | 0 % | 0 % | 243 → 243 MB, 0 % | |
| `hl-79000.load_settle_ms` | +1 % | −13 % | +15 % ▲ | 8,238 → 9,454 ms, +15 % | p ≈ 0.13: noise |
| `hl-79000.top_edits_cpu_ms_per_edit` | +3 % | +10 % | 0 % | 77.5 → 80.2 ms, +3.5 % | under 10 % |
| `hl-79000.edit_middle_cpu_ms` | +38 % (in spread) | −4 % | −14 % | | noise |

**Peak heap while a 20 MB file opens: justified, not fixed.** The pooled shift is likely real (p ≈ 0.03), but it is
not memory Editora keeps or allocates more of:

- `peak_heap_mb` samples heap *used*, garbage included, every 5 ms through the load and a 6 s settle, so it rises with
  however long G1 lets the young generation fill before collecting.
- A JFR recording of one open a side on this machine sampled the same allocation on both: 1,451 MB on master, 1,421 MB
  with the ADE. The top sites match (`FileWorkflowCoordinator.textStats`, RichTextFX's document build, byte copies),
  and none is ADE code.
- What the user sees is unchanged: retained heap 243 MB on both sides, and load and FX busy times within the runs'
  spread (−6 … +9 % across the three runs).

What remains is G1's choice of young-generation size, which moves with what else the JVM holds (feat/ade loads about
50 more classes at start). **For adl:** accept this, or have the probe report the allocation volume instead of the
used peak, which measures G1's timing more than Editora. Not changed here.

**This machine (second signal, noisy).** 5 reps a side under the shared lock, load 25–36:

| Area | Metric | master | master + ADE | Change | Spread |
| --- | --- | ---: | ---: | ---: | ---: |
| Typing | FX ms per key | 18.7 | 19.8 | +6 % | 55 % |
| | dispatch µs | 5,729 | 7,657 | +34 % (in spread) | 54 % |
| | newline FX ms | 12.2 | 16.9 | +39 % (in spread) | 167 % |
| Scrolling | FX ms per step | 12.7 | 12.8 | +1 % | 32 % |
| | jump FX ms | 38.1 | 45.1 | +18 % (in spread) | 42 % |
| Big file | loaded ms | 5,314 | 5,106 | −4 % | 53 % |
| | peak heap MB | 748 | 724 | −3 % | 16 % |
| Highlighting | edit in the middle, CPU ms | 760 | 570 | −25 % | 133 % |
| Agent panel | open ms | 180 | 190 | +6 % | 126 % |
| | FX ms per 100 chunks | 286 | 245 | −14 % | 58 % |
| Heap | live after start MB | 83.3 | 83.9 | +1 % | 0 % |

Where they disagree (typing dispatch and newline worse here, better on CI; peak heap worse on CI, better here), CI
wins, and the typing differences are inside this machine's spread.

**Startup (this machine, too noisy to judge).** Packaged app images, 9 interleaved rounds, ms from launch:

| | master median | master + ADE median | master min | master + ADE min |
| --- | ---: | ---: | ---: | ---: |
| Cold (fresh config): first paint | 8,459 | 7,776 | 5,029 | 5,786 |
| Cold: window shown | 5,844 | 5,265 | 3,508 | 4,007 |
| Warm: first paint | 9,669 | 7,945 | 5,462 | 5,191 |
| Warm: window shown | 6,093 | 5,233 | 3,832 | 3,883 |

Runs spread from 5 to 13 s, against about 0.7 s for first paint on an idle machine, so this measures the load, not
Editora. The medians favour feat/ade and the cold minimums favour master; neither is a finding. What does hold: an
IDE-only start of the packaged build loads no ADE class, and 16,455 classes in all against master's 16,533 (57 more
of Editora's own: the LSP slots, keep-awake's lazy inhibitor, the agent panel's transcript model; fewer JDK ones).
**Gap:** startup needs a quiet machine or the Mac (`scripts/measure-startup.sh -n 7`) before the master merge.

**Package size.** The app image is 271.7 MB against 271.2 MB (+0.5 MB, +0.18 %); gzipped, 154.9 MB against
153.7 MB (+0.75 %). The jar is 32.3 MB against 30.8 MB (+5 %); the AOT cache is 0.8 MB smaller.


## 13. Full CI

`full-tests.yml` dispatched on the readiness branch (master + `feat/ade` + this PR): run 48822603368. It is the first
time the Windows and macOS suites ran on the ADE.

| Job | Result |
| --- | --- |
| FX tests, windows-fx subset | Pass |
| FX tests, macOS shard 1 of 3 | Pass |
| Packaged app smoke (Linux), terminal probe, Node.js integration, compact Java integration | Pass |
| Pure tests, Windows | **Fail**: 9 tests in 5 classes |
| Pure tests, macOS | **Fail**: 3 tests in 3 classes |
| FX tests, macOS shards 2 and 3 | **Fail**: 5 tests in 4 classes, and 3 flakes |

The Linux shards of `ci.yml` on the readiness PR and the fix PRs fail on the same two keymap tests (C1 below).

| Id | Test | Where | Kind | Owner |
| --- | --- | --- | --- | --- |
| C1 | `SettingsResetFlowTest.aResetCarriesAMacrosKeyToTheDefaultKeymapAsAKeymapSwitchDoes`, `SettingsListEditorsFxTest.anExternalToolKeepsOneCommandPerRowAndItsKeyBindingFollowsARenameOrRemoval` | All three OSes | The Preview pane (#2289) bound Ctrl+Alt+9, the chord both tests use as a free one: every PR into `feat/ade` fails shards 2 and 6 | Fixed by the open #2293 |
| C2 | `AdeWorktreesTest.aProjectInASubfolderWorksInTheSameSubfolderOfItsWorktree`, `AgentPermissionGrantsTest.aWorktreeOfTheProjectStillGetsItsRules` | macOS, Windows | Every rerun. Two product bugs: git names the top by its real path (`/private/var` on macOS) and the folder was compared by its plain one, so a subfolder project's worktree chat ran at the top; a folder not made yet lost the project's Always rules | #2310 |
| C3 | `AdeWaysBackGitFailureTest` (6 tests) | Windows | Every rerun. Test bug: the copies' worktree links were fixed by replacing the template's path, but git writes the real (long) path and the runner's temp is an 8.3 short name, so every copy stayed linked to the template | #2313 |
| C4 | `McpStdioTest.aRelayWithARootHasTheCallsThatNameNoFileAnsweredAboutItsFolder` | Windows | Every rerun. Test bug: `--root /w` is not absolute on Windows | #2313 |
| C5 | `AdePautaChromeFxTest.everyMenuBarRowIsACommandRowWithItsChord` | macOS | Every rerun. Test bug: the system menu bar rightly draws plain rows; the test now checks each OS's bar | #2314 |
| C6 | `AdePreviewPaneFxTest.theClipboardKeysOtherButtonsAndTheInputMethodWork` | macOS | Every rerun. Test bug: the pane copies with ⌘C on a Mac, the test pressed Ctrl+C | #2314 |
| C7 | `MarkdownStreamCodeFxTest` (2 tests) | macOS | Every rerun. Exceptions leaked from two other FX tests (a scene built off the FX thread; an SFTP server closed under a running commit) | #2314 |
| F1 | `DapManagerSessionFxTest.restartWaitsForTheOldAdapterToExit` | macOS | Flake, 5 macOS runs since b4168af60, never Linux. **Not root-caused**: what was ruled out is in the PR; it now reports the old adapter's state, so the next failure names the cause | #2315 (diagnostics) |
| F2 | `LoginPromptFxTest.aDeclinedHostKeyIsTheUsersOwnChoiceAndAChangedOneIsSaidToBe` | macOS | Flake with a product cause: MINA clears a closed session's attributes, so a **changed** host key could be reported as **declined** | #2315 (Risk path) |
| F3 | `MarkdownPreviewFxTest.aReflowAtTheEndStaysAtTheEnd` | macOS | Flake with a product cause: a pulse before the reflow ran made the reader look short of the end | #2315 |

The logs are in the session notes (`ade-master-readiness/ci-full-48822603368/`).

**Second run, with every fix.** `ci/ade-readiness-all-fixes` merged this branch with #2310, #2313, #2314, #2315 and
#2293 on top of `feat/ade` as of #2302, and `full-tests.yml` ran on it (run 48835589392). The branch was for CI only
and was never proposed.

| Job | Result |
| --- | --- |
| Pure tests, Windows and macOS; windows-fx; macOS FX shards 1 and 2; packaged smoke; terminal probe; compact Java | Pass: C1 to C6, F2 and F3 hold |
| Node.js integration | **Fail**, then the job's 20-minute timeout: N1 |
| FX tests, macOS shard 3 | **Fail**: C7 again (C7b), F1 again, and R1 |

| Id | Test | Kind | Owner |
| --- | --- | --- | --- |
| N1 | `SourcelessFramesProbeFxTest` (3), `ServerReadyProbeFxTest` | **Product regression from #2300**: its js-debug watchdog, loaded with `node --require`, also ran in js-debug's worker threads, where stdin ends at once, and ended them. js-debug hashes scripts in one, so every JavaScript stop came back with no frames. Reproduced locally with js-debug v1.117.0 | #2322 |
| C7b | `MarkdownStreamCodeFxTest` (2) | Same leak as C7, from four more tool-window test rigs built off the FX thread | #2323 (merged; it also adds a guard that fails the test a leak comes from). #2324, the same fix, closed |
| F1 | `DapManagerSessionFxTest.restartWaitsForTheOldAdapterToExit` | **Product bug**: `ProcessRegistry` sent SIGTERM with `Process.destroy()`, which also closes Editora's ends of the pipes. The stand-in adapter's shell wrote as it shut down and died of SIGPIPE before its TERM trap ran; a real adapter or server that logs while stopping loses its cleanup the same way. SIGTERM now goes through the process handle, and the pipes close with the force-kill after the grace period | #2325 |
| R1 | `AdeRunningSectionFxTest.theCommandsActOnTheRowTheKeyboardIsInElseTheFirst` | Not macOS-only: it failed 4 times in 6 on Linux. A focus asked before the Running list's scroller had its skin (#2300) | Fixed on `feat/ade` by #2318 while this ran |

D6 (below) is why N1 and R1 reached `feat/ade`: no `feat/ade` PR runs the Node.js lane or the macOS shards.

**`feat/ade` merged with its required check red.** Since #2317 (`--remote-debugging-pipe`), `com.editora.browser` is
under its JaCoCo floor: 0.76 of lines covered, against 0.88. "Build & Test (JDK 25)" failed on #2317, #2318 and #2320,
and all three were merged, so every PR against `feat/ade` now fails it (#2321, #2322, #2324 among them). The browser
session owns the fix: a standalone PR with real-Chrome or fake-CDP coverage for the pipe code, floor unchanged. The
gap behind it is D7.

It happened again with #2323. Its uncaught-exception guard was merged with Linux shards 1 and 4 and "Build & Test"
red, ahead of the fixes for the leaks it reports. Until #2329 (open; it owns them) merges, `MapCardCostFxTest`,
`HighlightPassTest`, `GitRemoteCloneFxTest` and other classes fail in `feat/ade`'s Linux shards on every PR. Each
merge was reasonable on its own; protecting the branch (D7) would have held both.

## 14. Decisions for adl

- **D1** Ship the ADE in the next release as Alpha (recommended), or hide it behind a setting first (section 2).
- **D2** R7: should keep-awake block only idle sleep on Linux, as on macOS?
- **D3** Native review of the ADE's ru/zh/hi/nl/pl strings before or after the merge.
- **D4** Accept the +14 % peak heap *used* while a 20 MB file opens (section 12), or have the probe report allocation
  volume instead.
- **D5** Measure startup on a quiet machine or the Mac before the master merge (section 12: unmeasurable here today).
- **D6** Let `full-tests.yml`'s `pull_request` trigger cover `feat/ade` too, so a `full-ci` label works there. This
  review found 7 failure groups that no `feat/ade` PR had ever run into.
- **D7** Protect `feat/ade` the way `master` is. The repository's only ruleset, "Protect master branch", targets the
  default branch alone: no deletion, no force-push, and the required checks "Build & Test (JDK 25)", "Format (JDK 25)"
  and "Risk review". `feat/ade` has no ruleset and no branch protection, so a red "Build & Test" can be merged, and
  three PRs were (section 13). Proposed: add `refs/heads/feat/ade` to that ruleset's targets, or give it a copy. Not
  changed here: a repository setting for adl.

## In flight on feat/ade (not duplicated here)

Open PRs against `feat/ade` when this was last updated:

- #2321 B3: browser tools for the chat's agent.
- #2327 browser coverage back over its floor (the browser session).
- #2329 the leaks #2323's guard reports, fixed at their causes (until it merges, feat/ade's Linux shards fail).
- None from this review. #2322 (N1) and #2325 (F1) merged; #2324 (C7b) closed as a duplicate of #2323.

Merged during the review:

- From this review: #2297 (master merged in), #2299 (downgrade), #2302 (Stop), #2310, #2313, #2314 and #2315 (full-CI
  fixes).
- From other sessions: #2323 (C7b, and a guard against leaked exceptions), #2326 (Auto-fix decisions), #2293 (C1), #2298 (S2), #2311 (S3), #2301 (A2), #2305 (palette switches), #2295 (Terminal
  chords), #2300 (Running list), #2307 and #2318 (Stop and Running focus), #2292 and #2316 (test teardown), #2317
  (`--remote-debugging-pipe`), #2320, #2296 (guide in ten languages) and #2294 (Auto-fix plan).

## Draft: the feat/ade → master pull request

Not opened. For adl, once D1 is decided, the fix PRs are merged and `feat/ade` is up to date with `master`.
Title: **ADE window (alpha): agent sessions in their own window**.

```markdown
Merges the `feat/ade` integration branch: the ADE, a second kind of Editora window made for running agent sessions,
labelled Alpha. ADR 0023, docs/subsystems/ade.md, the user guide's ADE page.

## What it adds

- **Window → Open ADE** (Ctrl+Alt+A, ⌘⌥A), `editora --ade`, and Settings → Workspace → Start with.
- A sessions sidebar grouped by project (Needs you, unread, Ready to merge), each session a chat with its own ACP
  agent (the Claude Code CLI, the Editora Agent, any other) and, if you choose, its own Git worktree.
- The transcript (cards for tools, plans, permissions, subagents), the composer (queue, @-mentions, modes, models),
  and side panes: Plan, Tasks, Diff, Terminal, Files, Run (with the apps a chat started), Problems, Preview (the
  chat's own browser tab), PR.
- Worktrees and the ways back: Review, Undo, Rewind, squash or cherry-pick into the base, Open in IDE.
- Editora's own MCP tools in ADE chats, and side sessions a chat starts and hears back from.
- For the IDE's own users: the agent panel colours code, and Stop while the agent starts stops the turn.

## What it costs someone who never opens it

- The Window menu row. An IDE-only start loads none of the ADE (`AdeClassesNotLoadedTest`, a guard).
- Performance against master on CI's perf job: nothing user-visible over 10 %. Peak heap *used* while a 20 MB file
  opens is +14 % pooled, with the same allocation and retained heap (G1 timing; readiness doc, section 12).

## Compatibility

- Settings 208 → 215, seven additive steps. `ade-state.json` (4) and `sessions/` (catalog 2) are new files.
- A downgrade to 0.31.0 keeps every chat: the IDE's `agent-sessions.json` stays written, and chats 0.31.0 makes or
  uses come back on the return (#2299).
- Plugin API unchanged (`plugin-api.txt` has no diff); no new dependency; nothing for NOTICE.
- 1,074 new strings, in all 11 catalogs. ru/zh/hi/nl/pl are machine translations awaiting native review.

## Tested

- ci.yml on every PR into feat/ade; full-tests.yml (Windows and macOS suites) twice during the readiness review, runs
  48822603368 and 48835589392, and every failure fixed (readiness doc, section 13).
- By hand: Linux re-check 2026-12-11, Windows smoke 2026-12-11. **Not on macOS** (see the readiness doc, section 10).

## At merge

- [ ] `docs/subsystems/ade.md` and `docs/ade-plan.md`: status "on master since <date>".
- [ ] `full-ci` label on this PR, so the Windows and macOS suites run once more on the merge.
- [ ] Delete `feat/ade` after the merge, once the open PRs against it are retargeted to master.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
```
