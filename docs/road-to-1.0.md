# The Road to 1.0

As of 2026-12-16. Live, editable copy: [The Road to 1.0](https://claude.ai/artifact/D8Vui3Hs289bWV6ZmTRsDD).

Editora 1.0 ships when every feature on by default is stable, every alpha and beta has been graduated or cut, and
users can install, update and extend it without workarounds. The feature set is already complete for its scope
(evaluation of 2026-12-02); 1.0 is a promise about quality and stability, not a feature push.

## Why 1.0

The 1.0 label tells users three things: their files are safe, their setup will survive upgrades, and nothing on by
default is experimental. Today Editora is at v0.31.0 (released 2026-12-08), with master on 0.31.1-SNAPSHOT; the ADE
reached master after that release.

What stands between today and that promise:

- **Labelled features.** Eleven areas still carry a stage pill: the ADE (the session-first agent window, on master
  since 2026-12-13), GitLab and Vim mode are Alpha; AI, Agent, AI actions, MCP, Remote, Live collaboration, Plugins
  and Settings Sync are Beta.
- **Distribution.** macOS builds are signed and notarized; Windows installers are still unsigned (Certum Open Source
  chosen, not yet in the release workflow), and Update Editora shows notes and per-install steps (#2003) but cannot
  yet update in place.
- **Contracts.** The plugin API, settings schema (now 222), keymaps and the MCP tool surface need to be frozen as
  public contracts that 1.x keeps.
- **Confidence.** Flaky tests, coverage floors and the perf gate already run; 1.0 needs a run of clean releases to
  prove them.

## Definition of done

A build becomes 1.0 only when it passes every gate below; a release candidate that misses one is a 0.x release.

- [ ] **No stage pills on by default.** Every Alpha and Beta area is graduated, kept off behind an explicit opt-in
  labelled "Experimental", or removed.
- [ ] **Zero known data-loss bugs.** Save, Local History, encryption, remote save, live collaboration and ADE agent
  edits (Undo, Rewind, turn checkpoints, worktree removal) have no open data-loss issue.
- [ ] **Signed everywhere.** macOS notarized, Windows Authenticode-signed, Linux packages with artifact attestations.
- [ ] **Updates in place.** Users are told about a new version and can update from inside the app or through their
  package manager, with rollback.
- [ ] **Frozen contracts.** Plugin API, settings schema migration, keymap file format, MCP tools and CLI flags are
  documented as public and covered by compatibility tests.
- [ ] **Perf no worse than 0.31.** The release A/B against v0.31.0 shows nothing more than 10% worse on startup, heap
  per tab, frames per key or Find.
- [ ] **Green CI on three platforms.** Linux, macOS and Windows suites pass with no known flaky test left unfixed.
- [ ] **Two clean RCs.** Two release candidates in a row ship with no blocker found in 14 days of use.
- [ ] **Docs complete.** Every setting, command and language page in the bundled user guide is current; the website
  matches the release.

## Goals by area

Twenty-two goals: 4 done, 13 in progress, 3 not started and 2 waiting on a decision.

| Area | Goal for 1.0 | Where it stands (2026-12-16) | Status |
| --- | --- | --- | --- |
| Stability | No known data-loss bug in save, Local History, encryption or remote save | Core editor review and the 2026-12-07 release review (Highs, Mediums, Lows) merged; remote Local History still needs a design | In progress |
| Stability | Every flaky test root-caused, none rerun to green | Sweep 3 merged (#1988); flake fixes #2468, #2469, #2475 open | In progress |
| Performance | Release A/B gate on every tag; nightly perf stable | Gate + nightly in place (#1744, #1774, #1872); v0.31.0 A/B showed no regression | Done |
| Core editing | Vim mode graduates from Alpha | Review fixes (#1922) and engine test coverage (#2078) merged; still labelled Alpha | In progress |
| Languages | User-defined languages and servers stable | #1977, #1983 merged | Done |
| Debugging | Debugger on par with the big IDEs for the core languages | Gap rounds 1–6 done; debugger review items 1–16 merged; debugging from the ADE merged (#2438, #2452) | In progress |
| Git and forges | GitHub integration complete; GitLab graduates or stays opt-in | GitHub gaps closed (#2005, #2013); GitLab shipped as an off-by-default Alpha (#1956) | Needs decision |
| Collaboration | Live collaboration graduates from Beta | Shipped in 0.31.0 as a Beta (#2001); left: native-reviewed translations, website, more tests | In progress |
| AI and agents | AI, Agent, AI actions and MCP graduate from Beta | Editora Agent and the new AI Agent panel shipped in 0.31.0; MCP window routing merged (#1982); all still Beta | In progress |
| ADE | ADE window graduates from Alpha: sessions, worktrees, side panes, PR pane, Auto-fix | On master since 2026-12-13 (#2392), with the redesign (P1–P12); left: macOS smoke, native-reviewed translations, website | In progress |
| ADE | Harness trust items H1–H12: tools in trusted folders, turn checkpoints, outward gate, stuck detection | H1–H12 all merged; the last four (#2435, #2436, #2437, #2444) on 2026-12-15 | Done |
| ADE | IDE tools in the ADE: debugger, untested changes, file history by turn, session cost | IDE tools Phases 1–2 merged (T3 #2459 last); debugger phases 1–5 merged (#2438, #2452) | Done |
| ADE | ACP agents (Claude Code, Codex, Gemini, OpenCode) safe on v1; v2 behind an opt-in setting | ACP v2 V1 items merged and dogfooded with Codex and Claude Code; v2 waits for a stable spec | In progress |
| Remote | Remote (SSH, WSL, containers) graduates from Beta | Gaps left: remote Local History, HTTP client, project settings trust | Needs decision |
| Settings Sync | Settings Sync graduates from Beta | No open blocker recorded | Not started |
| Distribution | Windows installers Authenticode-signed | Certum Open Source chosen; signing not yet in the release workflow | In progress |
| Distribution | In-app update with signed checksums and rollback | Phase 1 merged (#2003): Update Editora shows release notes and per-install steps; signed checksums, swap on restart and rollback not started | In progress |
| Distribution | Package managers current: Homebrew tap, winget, Linux packages | Homebrew tap at 0.31.0, pushed by hand (release token still lacks tap write); winget gets a PR per release | In progress |
| Plugins | Plugin API frozen as 1.x; Plugins graduate from Beta | Moved from Alpha to Beta; API-version gating only (#1889); registry data needs re-signing | In progress |
| Contracts | Settings schema, keymap format, MCP tools and CLI flags documented as stable | Schema at 222 with migrations; no public stability doc yet | Not started |
| i18n | Every shipped language natively reviewed | UI in 11 languages, guide in 10; Russian, Chinese, Hindi, Dutch, Polish and the GitLab, collaboration and ADE strings are machine-translated; jdk.localedata in packaged builds unchecked | Not started |
| Docs | Bundled guide and website complete for 1.0 | Guide published per release (guide/v0.31.0) and site at 0.31.0; home page redesign around Editor, IDE and ADE open on the website | In progress |

## Milestones

0.31 shipped on 2026-12-08; two more 0.x releases and two release candidates lead to 1.0, each ending at a gate. No
dates are set yet (open decision 6).

| Phase | Lands | Ends at gate |
| --- | --- | --- |
| 0.31, shipped 2026-12-08 | Editora Agent, live collaboration (Beta), GitLab (Alpha), Update Editora panel | Decisions made |
| 0.32 Graduate or cut | All 11 alphas and betas settled, remote gaps settled, Vim and the ADE out of Alpha, flaky tests at zero, Windows signing, in-place updates | Feature freeze |
| 0.33 Freeze | Plugin API 1.x, stable contracts doc, native i18n review, docs and website, ADE guide translated | Contracts frozen |
| 1.0 RC1, RC2 | 14-day soak each, perf A/B vs 0.31.0, blocker fixes only, then tag v1.0.0 | 1.0 ships |

0.31 landed the work that was in review, 0.32 settles every labelled feature and finishes distribution, 0.33 freezes
what 1.x promises, and the RCs prove it.

## Not in 1.0

These are proposed for 1.x, so they cannot hold the release:

- **Go to Symbol in Project on remote hosts**: needs remote source streaming.
- **Live collaboration over an SSH relay**: v1 uses a direct TLS WebSocket and an invite link.
- **JNA to FFM migration and upstreaming the vendored forks** (Flowless, RichTextFX): no user-visible change.
- **Translations shipped by plugins**, and CJK and right-to-left font support.
- **New languages, forges or AI providers** beyond those in 0.31.
- **ADE cloud sessions, remote control, scheduled tasks and a web UI**: left out of the ADE plan on purpose; the ADE
  stays a local desktop window.
- **ACP v2 as the default protocol**: stays opt-in until the spec is stable and agents drop v1.

## Open decisions for adl

1. **Alpha and beta fate.** For each of the eleven labelled areas, the ADE included: graduate, keep as opt-in
   Experimental, or cut before 1.0.
2. **Remote gaps.** Whether remote Local History, the HTTP client on remote files and remote project settings are 1.0
   requirements or 1.x.
3. **Update signing key.** Ed25519 or GPG for the signed checksums the in-app updater checks.
4. **Stable contracts list.** Which surfaces 1.x promises not to break: plugin API, settings schema, keymap files, MCP
   tools, CLI flags, theme files.
5. **Release candidate window.** Whether 14 days of use per RC is the right soak time.
6. **Target date.** Whether 1.0 is held to a date or ships when the gates pass.
7. **ADE in 1.0.** Whether the ADE must leave Alpha for 1.0, or ships in 1.0 as an opt-in window (Window ▸ Open ADE,
   `--ade`) that graduates in 1.x.
