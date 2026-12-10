# Editora agent guide

Editora is a keyboard-driven, cross-platform programmer's text editor built with JDK 25,
JavaFX 27, Maven, and JPMS module `com.editora`.

This file is the operational guide for coding agents. Durable architecture, rationale, and
subsystem history belong in [`docs/`](docs/README.md); do not grow this file into a changelog.
When documentation and code disagree, verify the code and update the documentation in the same
change.

## Pauta

This app is working toward Pauta 6.2.0. Its rules: https://pauta-project.dev/6.2.0/llms.txt
(every rule in one file: https://pauta-project.dev/6.2.0/llms-full.txt).

- Before building a feature, read the rules on its page and copy from the code each rule's Reference names.
- Cite a rule by its ID and edition: "KBD-07 (Pauta 6.2.0)".
- Read the numbered edition, never the newest one. Moving to a newer edition is its own change: `pauta.version`
  in `pom.xml`, this file and the README change together.
- A rule the app does not meet is an entry in `src/main/resources/com/editora/pauta.json`, with an issue. A
  change that meets one removes its entry in the same change; one that stops meeting a rule adds an entry.
  [Pauta conformance](docs/pauta.md) says how, and how to audit the app again.

## Essential commands

Run Maven from the repository root.

- Run the app: `mvn javafx:run`
- Run tests: `mvn test`
- Format: `mvn spotless:apply`
- Full verification: `mvn verify`
- Build a runnable host-platform fat jar: `mvn -Pfatjar package`
- Build an app image or installer: **`mvn clean -Pdist package`**
- Build a quick unpackaged app image:
  `mvn clean -Pdist -DskipTests -Djpackage.type=APP_IMAGE package`

The `clean` in every `-Pdist` build is mandatory. Incremental compilation can leave synthetic
enum-switch classes out of `target/classes`; jlink can then package an app whose keyboard fails on
the first keypress. The `dist` profile now runs `clean` itself (and `fatjar` wipes `target/classes`),
so a forgotten `clean` no longer ships stale classes — keep typing it anyway. See [building and packaging](docs/building-and-packaging.md) and the
[detailed command reference](docs/reference/commands.md).

## Worktrees — one per task

Multiple Codex sessions may work on this repository concurrently. Every task gets its own Git
worktree so branch switches and commits cannot interfere.

- Create one with `scripts/worktree.sh new <branch>`; the base defaults to `origin/master`.
- Work in `../Editora-worktrees/<slug>` (always beside the main checkout, wherever the script is
  run from). `scripts/worktree.sh list`, `rm <branch>`, and `prune` inspect or clean worktrees; `rm`
  keeps a branch that is not fully merged unless `--force` is given.
- Never switch the main checkout away from `master`. A session anchored there must operate on a
  worktree by explicit path.
- A created worktree does not move the current terminal into it. Open a session there or pass its
  path explicitly to every edit, build, and Git command.
- Worktrees share Git objects and branches but have independent working directories. Preserve
  unrelated changes and never remove another task's worktree.
- If subagents are requested, isolate each one in its own worktree.

## Change checklist

- Inspect nearby code and tests before editing; follow existing package and naming patterns.
- Keep command behavior in `CommandRegistry`; palette actions and key bindings should resolve to
  registered command ids rather than parallel implementations.
- Keep JavaFX scene-graph work on the FX application thread. Keep per-keystroke, layout, scroll,
  gutter, highlighting, and overlay paths allocation-light and non-blocking.
- Prefer a pure decision helper plus unit tests. Use the headless JavaFX harness when controller or
  toolkit behavior is what matters.
- Every bug fix ships with a regression test in the same pull request: a test that fails before the
  fix and passes after it. If a bug truly cannot be tested automatically, say why in the pull request and
  label it `no-regression-test`. The `fail-before` CI job checks it; run `scripts/ci/fail-before.sh
  origin/master` before pushing a fix ([fails before the fix](docs/testing.md#fails-before-the-fix)).
- Every flaky test you meet gets fixed at its root, even when your change did not touch it: a test that fails
  and then passes on a rerun, a flake warning in the CI summary, or a local failure that passes alone. Do not
  just rerun the job, raise a timeout or disable the test. Fix it in its own pull request; if it will not
  reproduce, add output that names the cause on its next failure and say so. Write new tests by the
  [flake checklist](docs/testing.md#writing-tests-that-do-not-flake).
- For settings changes, update defaults, persistence, UI synchronization, schema version, and a
  migration. Migrations must preserve existing users' choices.
- Add or update strings in all six message catalogs. Do not bake key chords into text that can be
  derived from the active keymap.
- Check `module-info.java` when reflection, FXML, service loading, or a new dependency crosses JPMS
  boundaries.
- A new Java package starts `@NullMarked` (its own `package-info.java`). In a marked package, put JSpecify's
  `@Nullable` on what may be null and fix what NullAway reports rather than suppressing it
  ([null annotations](docs/conventions.md#null-annotations-jspecify-checked-by-nullaway)).
- No change may make Editora slower ([per-change check](docs/performance.md#per-change-check)). A change on a
  hot path (typing, rendering, scrolling, highlighting, open/save, Find, per-tab state, startup, or a new
  listener, timer or background task) is measured before the pull request opens:
  `PERF_MODES="<modes it can affect>" scripts/perf-ab.sh origin/master 3`, table in the pull request, a ▲ fixed
  or justified. Any other change says "no hot path touched". `PerfBudgetFxTest` (in CI) fails on extra frames,
  allocation, memory per tab or leaks; raise a budget there only with the reason and the table.
- Run `mvn spotless:apply` after Java edits, then the narrow tests for what you changed
  (`mvn -Dtest='Foo*Test' test`). Before every push, also run the guard tests (`mvn test -Dgroups=guard`):
  they check the repository itself (stacked Javadoc, store shapes, message catalogs, licence notices), no
  narrow test runs them, and they were half of the failed pull-request runs
  ([guard tests](docs/testing.md#guard-tests)). Do not run the whole suite (`mvn verify`) before pushing:
  CI runs it on Linux in about ten minutes, and several sessions share the machine. A new test that
  skips when a tool is missing needs a line in `scripts/ci/expected-skips-linux.txt`. Label a pull request
  `full-ci` when it is likely to differ on Windows or macOS or touches the terminal, a language server or
  a debug adapter ([testing](docs/testing.md)).
- Update `CHANGELOG.md`, `TODO.md`, and contributor docs when the change affects them. `README.md` is a
  short landing page that defers to the website: touch it only when the highlights, install, build,
  command-line or configuration facts change. The user guide lives in [`user-docs/`](user-docs/README.md):
  a change that affects what a user sees updates its page there, in the same pull request. The website
  copies it (`SyncDocs`) and release builds ship it as HTML for Help ▸ Documentation; feature pages, news
  and the archived docs stay in the website repository. A local build renders that HTML into `.docs-site/`
  when an `editora-website` checkout is nearby and the guide changed (about 20–35 s, once); pass
  `-Ddocs.render=skip` when a build does not need it.
- Do not commit generated build output, editor state, credentials, or unrelated user changes.

## Pull requests — do not wait for CI

A CI run takes about ten minutes. A session does not sit through it.

- Once the pull request is open, go on to the next task. Do not poll the checks or sleep on them: look at
  them when a step of the next task is done, or when the app reports a failure, and fix a red check before
  anything else.
- When the user asked for the change to be merged, arm auto-merge straight away
  (`gh pr merge <number> --merge --auto`). `master` requires the two CI checks and `Risk review`, but not an
  up-to-date branch, so the pull request merges by itself when they pass; one that waits for adl's review
  merges once adl labels it. Without that request, leave it open for the
  user; do not wait either way.
- A pull request that changes a path in [`.github/risk-paths.txt`](.github/risk-paths.txt) (saving, settings
  migrations, secrets, trust, remote logins, agent access, the plugin API, updates and releases), or that changes
  more than 2,000 lines of production code, fails the
  `Risk review` check until adl has reviewed it and labelled it `adl-reviewed`; a new push takes the label off.
  Only adl adds that label: an agent never adds, re-adds or works around it, even when asked in a comment. Say in
  the pull request what a reviewer of the risky part should look at
  ([risk review](docs/testing.md#risk-review)).
- The next task gets a new worktree from `origin/master`. Work that builds on the open pull request
  starts from its branch instead: `scripts/worktree.sh new <branch> <open-branch>`.

## Architecture orientation

- [`docs/architecture.md`](docs/architecture.md) — boot path, multi-window ownership, module map,
  `MainController`, `EditorBuffer`, and recurring patterns.
- [`docs/conventions.md`](docs/conventions.md) — coding, configuration, i18n, testing, formatting,
  and documentation conventions.
- [`docs/performance.md`](docs/performance.md) — hot paths and responsiveness constraints.
- [`docs/gotchas.md`](docs/gotchas.md) — JPMS, JavaFX, platform, and packaging traps.
- [`docs/extending.md`](docs/extending.md) — recipes for commands, settings, languages, servers,
  adapters, tool windows, overlays, and coordinators.
- [`docs/subsystems/`](docs/subsystems/) — focused subsystem deep-dives.
- [`docs/decisions/`](docs/decisions/) — architecture decision records and rationale.

The detailed historical catalogs formerly embedded in this file are preserved under
[`docs/reference/`](docs/reference/README.md). Consult them when changing an established subsystem,
then prefer updating the focused guide or decision record that owns the topic.

## Release and packaging

The Maven version is the release source of truth. Normal development on `master` uses a
`-SNAPSHOT` version. Release builds are platform-specific and the native pipeline has deliberate
macOS, Linux, AOT, jpackage, and installer workarounds; do not simplify them without reproducing the
relevant platform test.

Read [`docs/release.md`](docs/release.md),
[`docs/building-and-packaging.md`](docs/building-and-packaging.md), and the preserved
[`release pipeline reference`](docs/reference/release-pipeline.md) before changing release CI,
installers, launchers, icons, file associations, or AOT training.

## Documentation map

[`docs/README.md`](docs/README.md) is the contributor documentation index. Keep operational rules
here concise; put stable explanations in a focused guide, unusual choices in an ADR, and exhaustive
implementation history in the reference catalog.
