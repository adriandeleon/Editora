# Testing

```
mvn test                          # everything (pure + FX harness)
mvn test -DexcludedGroups=fx      # pure suite only (fast, no toolkit)
mvn test -Dgroups=guard           # the guard tests: before every push
mvn verify                        # tests + Spotless check + JaCoCo coverage floors
```

## Prefer pure logic

The bulk of the suite is **pure logic** — keymap resolution, config merge, highlighting spans,
the editing helpers (`Indenter`, `Commenter`, `MarkdownLint`, `MarkdownLintFix`, …), parsers
(`StatusParser`, `DiffParser`, `MaidOutput`, …). These are fast and need no toolkit.

The cheapest way to cover the toolkit-bound packages (`ui`, `editor`) is to **extract a pure
decision helper and unit-test that** rather than drive the UI: effective-visibility/gating
predicates, caret-navigation math, path keying, and the like. See `ui/Chrome`, `editor/TextNav`,
`io/PathKeys` for the pattern. When you write a feature, factor the decision out of the
JavaFX code so it can be tested directly.

## Guard tests

Some tests check the repository, not the program: no Javadoc comment stacked on another
(`StackedJavadocTest`), a store's shape pinned to its schema version (`StoreShapeGuardTest`), the six
message catalogs in step (`MessagesTest`), every shipped dependency named in `NOTICE`
(`NoticeCoverageTest`), every place that starts a process classified by locale
(`ChildLocalePolicyTest`), the workflows' pinned actions (`ReleaseSupplyChainTest`), the `fx` tag on every
test class that starts the toolkit (`FxTestTagsTest`), the shape of `CHANGELOG.md` (`ChangelogFormatTest`), colours
from the state tokens, no fixed colour in a component rule and no contrast ratio in an FX test
(`StyleColourGuardTest`), no NullAway report suppressed in `src/main` (`NullAwaySuppressionTest`), no test that sleeps
(`NoSleepInTestsTest`, see [waiting](#waiting-tests-do-not-sleep)), a config-history fixture for the last release
(`ConfigHistoryFixtureGuardTest`, see [config history](#config-history-every-releases-settings-still-load)), no class but
`Os` reading `os.name` or guessing the system from a path separator (`OsTest`), no new dependency
cycle between packages and no Gson outside LSP and DAP (`ArchitectureTest`, see
[architecture](architecture.md)), no moditect module whose dependency tree needs Maven Central during `-Pdist`
(`ModitectResolutionTest`), the native image's metadata in step with the classes the app reflects on
(`NativeMetadataTest`, see [the native image](native-image-staticfx.md#reviewed-metadata)). A change anywhere can
break one, and the narrow tests for the change never run them, so they failed first in CI: in the week to
12 November 2026 they were the only failure in 17 of the 35 pull-request runs that failed, each a
fifteen-minute run spent on something that takes seconds to check.

They carry `@Tag("guard")`. Run them before every push:

```
mvn test -Dgroups=guard
```

That is 47 classes and 192 tests, under a minute once the project is compiled, most of it Maven
starting.

A new test of this kind gets the tag. It qualifies when it is pure (no toolkit), reads source files,
resources or build files rather than exercising behaviour, and takes a second or two at most. The whole suite
still runs them in CI; the tag only makes them cheap to run first. `ArchitectureTest` is the one exception to
the time limit: ArchUnit reads all of `target/classes` (about 6,000 classes, some seven seconds), and it needs a
compiled project rather than the sources.

## Risk review

The code is too big for one person to read every change, so review goes where a mistake costs most.
[`.github/risk-paths.txt`](../.github/risk-paths.txt) lists those paths in groups: saving and users' files, settings
files and their migrations, secrets and encryption, trust (what may run code), remote connections and their logins,
what agents and other processes may reach, the plugin API, and updates, downloads and releases. A pull request that
changes one of them fails the `Risk review` check (`.github/workflows/risk-review.yml`) until it carries the
`adl-reviewed` label; a push after that takes the label off, so the review is of what merges. Every other pull
request passes the check at once and merges on green CI.

A change that is large also waits, wherever it is: more than 2,000 lines added and removed in production code
(`src/main/**`, `scripts/**`, `packaging/**`, tests and docs not counted; `RiskPaths.SIZE_LIMIT`). In the 150 pull
requests merged before 29 November 2026 the median changed 147 such lines and 5 changed more than 3,000. A whole
feature still goes in one pull request; one that size is simply the one nobody reads closely unless asked to.

Only adl adds the label. `.claude/settings.json` denies the `gh` commands that would add it, and
[AGENTS.md](../AGENTS.md) says an agent never does. The check blocks a merge because it is one of `master`'s
required checks (the ruleset names it `Risk review`). It became one on 10 December 2026, after a pull request
with auto-merge armed merged on the other two checks while it was still red.

The globs are java.nio `PathMatcher` globs from the repository root (`*` stays in a directory, `**` crosses them),
and a `!` line takes paths back out: `ConfigSchema.java`, whose version every new setting bumps, is out. The script
tests (`ci.RiskPathsTest`) fail when a glob matches no tracked file, so a rename cannot drop a path from review.
Measured against the 100 pull requests merged before 29 November 2026, the list catches 29 of them, most for
the MCP server and the Claude IDE bridge, settings migrations and trust prompts. Tune it by that number: a list
that catches most pull requests turns into a label added without reading.

## AI review

`.github/workflows/ai-review.yml` has Claude review each pull request when it opens or leaves draft, in a fresh
context with only the repository, [AGENTS.md](../AGENTS.md) and the diff. Most changes are written by an AI
session, and a reviewer that shares none of its reasoning catches what it missed. It looks for bugs first, then
data loss and security (the paths in `.github/risk-paths.txt`), fixes whose test cannot fail, change-checklist
misses and unmeasured hot-path work. It posts up to ten inline comments marked High, Medium or Low, and one
summary comment that it updates in place. It never pushes, approves, merges or labels, and no check fails on
what it says: it is advice to weigh, like any review.

It runs once per pull request, not on every push, because each review costs Anthropic usage. Label a pull
request `ai-review` to run it again after more commits. It needs a repository secret, either
`CLAUDE_CODE_OAUTH_TOKEN` (from `claude setup-token`, billed to a Claude subscription) or `ANTHROPIC_API_KEY`
(billed per token); without one the job leaves a notice and passes. The model is set in the workflow's
`claude_args`.

## Fails before the fix

Every bug fix ships a test that fails before the fix and passes after it ([AGENTS.md](../AGENTS.md)). The
`fail-before` job in `ci.yml` checks the first half on every pull request that is a fix (its title starts `fix:` or
`fix(scope):`, or its branch `fix/`): `scripts/ci/fail-before.sh` puts the test classes the change adds or edits
on the base commit's code in a scratch worktree, without what the change added there, and runs them. "The code"
is `src/main`, `src/native`, `scripts`, `.github` and `user-docs` (`FailBefore.CODE_ROOTS`): a fix to a screenshot script, a
workflow or the guide is tested by a test that reads that file, and with only `src/main` rolled back it ran against
the fixed file and passed (#1963). The tests, their resources and the build files stay as the change has them.
When every test passes and the change edits `pom.xml`, they run once more with the old `pom.xml` as well, so a test
that reads the pom can show a build fix (#2557); only a test that fails there changes the verdict.

| Result | Meaning | Job |
|---|---|---|
| A test fails | The change fixes something a test can see. | passes |
| Every test passes | None of the change's tests shows the bug. | **fails** |
| No test class added or edited | The fix has no test. | **fails** |
| Inconclusive | The change's tests need its new code to compile (a helper it adds, a widened method), or the ones that compile pass and others were left out, or all of them skipped. | passes, with a warning |

Other test classes that do not compile against the old code are left out, a few rounds at most; helpers such as
`WindowRig` call into test classes, so they cannot all go. A fix whose bug cannot be tested automatically, or
one whose failing test is one the change does not touch (it makes a red test green again), is labelled
`no-regression-test` and the pull request says why or which test.

Run it before pushing a fix, from its worktree (about two to three minutes, most of it compiling):

```
scripts/ci/fail-before.sh origin/master
```

Tried on two fixes already merged: `9d902ce9b` (LSP edit placement) fails it, because the test it edits
passes on the old code (the test that caught the bug was another, unchanged one), and `507345c48`
(exception filters) is inconclusive, because its unit test calls a method the fix made visible. It is not a
required check, so it fails loudly without blocking a merge; make it required once its verdicts have been
trusted for a while.

## Config history: every release's settings still load

"Migrations must preserve existing users' choices" (AGENTS.md) is checked against real files. Under
`src/test/resources/com/editora/config/history/<version>/` there is one fixture per release from 0.20.0 on:
`config/`, the config folder that release wrote **through its own code** (preferences with key bindings,
session, bookmarks, breakpoints, notes, abbreviations, trusted folders, recent files, Find history), with
every value changed from that release's default, and `choices.json`, what was changed.
[`scripts/ConfigHistoryFixtures.java`](../scripts/ConfigHistoryFixtures.java) makes them: it checks the
tag out into a throwaway worktree, compiles it, and runs
[`scripts/confighistory/WriteFixture.java`](../scripts/confighistory/WriteFixture.java) against that
build's classes. The README beside the fixtures lists how each one was made.

`ConfigHistoryMigrationTest` loads each fixture with today's code and checks that it loads with no
`ConfigLoadProblem`, ends at the current schema versions, holds every choice (or the documented equivalent,
in `migratedSettings`, where a step renamed or reshaped a setting), loads the same twice, and keeps it all
through a save and another load. When it fails, a change lost a user's choice: fix the migration, not the
expectation. `ConfigHistoryFixtureGuardTest` (a guard) fails when the release that `pom.xml`'s version
follows has no fixture, so the bump after a release needs one:

```
nice java scripts/ConfigHistoryFixtures.java X.Y.Z
```

A new setting that a migration will reshape is worth adding to `WriteFixture`'s choices, so that the next
release's fixture carries it.

## The headless-FX harness

Real controller behavior (Zen toggling chrome, Simple-mode stripping, tab/window lifecycle, the
coordinators) is covered end-to-end by a **TestFX** harness running over JavaFX's built-in
**Headless Glass platform** (`-Dglass.platform=Headless`, part of `javafx.graphics` since 26), so
FX tests run headless on CI with **no display/xvfb** — no Monocle jar, no native libs, nothing
vendored. The harness only uses `FxToolkit` to boot the toolkit; it never drives the TestFX robot
(no `clickOn`/key simulation — everything goes through `runOnFx`/`callOnFx` + reflection), so the
prototype platform's input/rendering limitations don't apply.

- All FX tests are tagged `@Tag("fx")`. Run the pure suite alone with
  `mvn test -DexcludedGroups=fx`. `FxTestTagsTest` holds it: a test class that boots the toolkit, uses
  `FxWindowFixture` or calls `runOnFx` / `callOnFx` / `drainFx` without the tag fails it. An untagged FX test
  ran in the pure lanes with a toolkit they are not meant to have, and in no FX lane. An opt-in probe that
  needs the toolkit carries both tags, `probe` and `fx`.
- **`FxTestSupport`** boots the toolkit once (the Headless platform + `Fonts.load`/`Messages.init`
  + the AtlantaFX UA sheet + the classloader pin) and exposes `runOnFx`/`callOnFx` + reflection
  helpers (`field`/`invoke`/`call`) to read private `@FXML` nodes and call private methods. Tests
  run on the **classpath** as the unnamed module, so `setAccessible` is unrestricted.
- **`FxWindowFixture`** builds a real window via `WindowManager.buildWindowForTest()` — a
  package-private seam mirroring `buildWindow` — against a temp config dir. **If that boot path
  changes, the fixture/seam must track it.** Its idempotent `dispose` force-releases controller,
  plugin, shared-config, and temporary-file resources without opening user-facing close prompts.
  It also points `SharedConfig.setExportDirectory` at a temp folder of its own (`fx.exportDir`), so
  Export Configuration — which the command sweep runs — never writes a zip into the real home
  directory. A test window must not write outside its temp folders; a new default destination under
  `user.home` needs the same seam.
- **Screenshots** come from the same fixture: `FxTestSupport.writeShot` writes a scene at 2x (render scale 2
  and a 2x snapshot transform). A test's `shot()` helper writes only with `-Deditora.test.shots=<dir>`, and the
  website's screenshot harness (`Shots`, run by `scripts/screenshots/Shoot.java`) is built on it too; see
  [screenshots.md](screenshots.md).
- For tests with workers or deferred FX callbacks, own the fixture and any test threads with
  **`AsyncTestScope`**. Use its worker/Future, latch, and FX barriers instead of `Thread.sleep`; the
  scope reports exceptions from its threads and uncaught FX callbacks before closing every owned
  resource.
### Waiting: tests do not sleep

QUAL-07 (Pauta 6.2.0): no test calls `Thread.sleep`, a `TimeUnit` sleep or a timed `LockSupport` park, and
`NoSleepInTestsTest` (guard) fails on one anywhere in `src/test/java`, and on a static import of `Thread.sleep`
or of `LockSupport`'s parks, since a bare `sleep(10)` can't be told from a method of the test's own. A sleep waits for a guess at how long
something takes: too short on a loaded machine (a flake), too long everywhere else. Wait on the thing itself,
in this order:

1. **The event.** A latch or `CompletableFuture` the code or a test hook completes, a listener, a process's
   output line or `onExit()`, a port that accepts, `AsyncTestScope.await` / `awaitWorker` / `awaitFx`,
   `SharedConfig.awaitWrites()`, `drainFx()` after work that answers on the FX thread, `OffFx.runnerForTest`
   (or `OffFxInPlace`) so off-FX work lands before the call returns, `EditorBuffer.settlingForTest()` /
   `settledEditsPendingForTest()` for the settled-edit milestones, a thread's `join()`.
2. **`com.editora.testkit.Await`**, for state nothing announces (a row the FX thread added, a line a fake
   recorded): `Await.until(() -> cond, "what")`, `holdsWithin`, `value`. It re-checks after each FX pulse while
   the toolkit runs, at once when a fake calls `Await.changed()`, and otherwise every 20 ms: the one wait on a
   clock, for a pure test with no event or an FX thread held on purpose. Never call it on the FX thread. The
   package-local wrappers (`FxTestSupport.awaitFxCondition`, `OnFx`, `PulseChecks`, `EventuallyFx`, `FxPulses`)
   read the condition on the FX thread or count pulses on top of it.

- **Never throw away a bounded wait's answer.** `Await.holdsWithin(cond, 2 s);` followed by an assert of `cond`
  is a sleep in disguise: under load the wait gives up quietly and the assert fails. Use `until` (it waits the
  default 30 s and names what never came) for what must happen, and `assertFalse(holdsWithin(...))` or a witness
  for what must not. `NoDiscardedWaitInTestsTest` (guard) fails on a statement that starts with a `holds…Within`
  call.

- **"Nothing happened" needs a witness**, not a pause: wait for something that proves it would have happened by
  now (the worker drained, the debounce's timer stopped, a later request answered in order), and add a small
  documented `…ForTest` seam when none exists.
- **A fake that must be slow** holds on a latch the test releases (in a `finally` or `scope.onClose`).
- **A file time that must differ** is set with `Files.setLastModifiedTime`, or the code takes a test clock
  (`DiskFacts.clockForTest`, `GitService.setNanoClockForTest`).
- A sleep inside a script or program a test runs (Python's `time.sleep`, a shell `sleep 60`) is not the test
  waiting and is allowed; a Java program compiled from a test's text block waits with `join(ms)` or a monitor so
  the guard stays exact.

- Persistence tests should hold work at a real commit boundary and assert the surviving bytes and editor
  state, rather than merely checking that an exception was thrown. The save-ordering, atomic-write, Replace
  in Files, and Local History restore tests use the app-wide document-write sequencer and injected I/O
  boundaries to cover stale completion, concurrent changes, and failed replacement without timing sleeps.

- A question a save puts to the user is answered through its real dialog, every way it can be answered
  (`SaveDecisionsFxTest.answerDialog` presses a button of the dialog with a given header, or closes it).
  What cannot run in a test is injected at the boundary instead: `FileWorkflowCoordinator.saveAsTargetChooser`
  stands in for the native file chooser, and `elevationProcess` for `pkexec`/`osascript` — a test never
  launches a real elevation helper; `AdminSaveDecisionsFxTest` runs the same script without privileges.

### Every command is run

`CommandSweepFxTest` builds a real window and runs **every** id in its `CommandRegistry` through
`CommandRegistry.run`, in five states (a fresh window, an unsaved new buffer, a text file, a Markdown file,
and a project window on a Git repository). It fails when a command throws, leaves an uncaught exception on
the FX thread or a worker, starts a program other than `git`, or reaches for the network. A `*.toggle*`
command runs twice, so both directions are exercised and the setting is back where it was.

- **A new command is covered without touching the test.** The feature under it still needs its own tests;
  this one covers the binding from the id to the action and the guard in front of it.
- A command that cannot run headless goes in `EXCLUDED` with a one-line reason. One that ends at a native
  file chooser — which the Headless platform refuses with an exception — goes in `NATIVE_CHOOSER`: it runs
  up to the chooser. Both lists fail the test when an entry is stale.
- Modal dialogs are answered with Cancel/No as they appear, so confirmations are exercised and never
  accepted. Printing answers "no printer" (`ExportCoordinator.printJobs`): no job reaches a real printer.
- The sweep window's external tools (`gh`, `rg`, `typst`, `dot`, Maven, npm, …) are pointed at a path that
  does not exist, so the run is the same on a developer's machine as on CI. A command that needs one of them
  to do anything is only covered up to its "not installed" guard.
- The same class checks that every chord of every bundled keymap, and every menu-bar entry, names an id the
  window really registers (`KeymapsTest`/`MenuBarModelTest` check them against the message keys only).

### The surefire config that makes it work

In `pom.xml`:

- `<useModulePath>false</useModulePath>` — classpath mode.
- `--enable-native-access=ALL-UNNAMED` — JavaFX loads its test natives from that unnamed module;
  declaring the access keeps the JDK 27 lane free of restricted-native-access warnings.
- headless system properties: `glass.platform=Headless`, `prism.order=sw`.
- `javafx.cachedir=target/openjfx-cache-${surefire.forkNumber}`: each fork extracts JavaFX's native
  libraries into its own directory. Forks sharing `~/.openjfx/cache` can delete a library another fork
  is still writing (see [gotchas.md](gotchas.md#test-jvms-must-not-share-javafxs-native-library-cache)).
- `<argLine>@{argLine} …</argLine>` — **the `@{argLine}` token is mandatory** so JaCoCo's injected
  coverage agent (set via the `argLine` property) survives. A plain `<argLine>` would clobber it.
- `-javaagent:…-test-agent.jar` — `HeadlessBlit` (in `com.editora.testkit`, jarred at `process-test-classes`)
  replaces the body of the Headless platform's `HeadlessWindow.blit`, which copies each painted frame to the
  screen one pixel at a time and allocates an `IntBuffer` view per pixel. Whether the JIT removes those
  allocations depends on what the JVM ran before: after a few hundred FX test classes it stopped doing so, and
  `CommandSweepFxTest` spent over a third of its FX-thread time in that copy (60 s to 195 s on the same
  CI shard). The agent copies whole rows into the same screen buffer. `HeadlessBlitFxTest` checks that it is
  installed under Maven (`editora.testAgent=on`) and that a painted window still lands at its place on the
  screen. A test run outside Maven (an IDE) runs without it and is only slower.

Because the backend ships inside JavaFX, it can never go stale on a JavaFX bump — unlike the
previously self-built Monocle backend it replaced (see
[dependencies.md](dependencies.md#the-headless-test-backend-no-vendored-dependency)).

### The suite-wide timeout

`src/test/resources/junit-platform.properties` sets `junit.jupiter.execution.timeout.default = 5 m`:
no test method and no lifecycle method (`@BeforeAll`, `@BeforeEach`, …) may run longer. A test that
waits forever is then reported by name instead of holding its CI job until the job's own 30-minute
limit kills it. The slowest whole test class in CI takes about a minute, so the limit only ever
catches a hang.

A test blocked where an interrupt cannot reach it (a socket close under a blocked read, a native call) is
not ended by that timeout. The CI pure and FX jobs therefore start `scripts/dump-stuck-jvms.sh` in the
background: a few minutes before the job limit it writes `jcmd Thread.print` for every JVM still running,
and the "Thread dumps of a hung test run" step prints them, so a hang names where it stuck.

- The timeout **interrupts** the thread running the test. A wait that ignores interruption is only
  reported once it returns, and a test that leaves the FX thread itself stuck (a dialog nobody
  answers) still stalls every FX test after it — each for five minutes.
- A test that is meant to run longer says so with its own `@Timeout`, which wins over the default. The
  long opt-in probes (`JavaTypingSoakProbeTest`, `JavaProjectEditingProbeTest`,
  `JavaEditingCostProbeTest`) do.
- Timeouts are off while a debugger is attached (`junit.jupiter.execution.timeout.mode =
  disabled_on_debug`). To run without them otherwise, pass
  `-Djunit.jupiter.execution.timeout.mode=disabled`.

## Download and install tests

Code that downloads, verifies and unpacks things (`install/InstallService`, `plugin/PluginRegistry`,
`plugin/PluginInstaller`, and the `ui` coordinators over them) is tested without the network and without
installing anything outside a JUnit temp dir.

- **`io/LoopbackDownloads`** (test tree) is a JDK `HttpServer` on `127.0.0.1:0` plus an `HttpClient` that
  sends every request to it. Production code is still given real-looking URLs
  (`https://download.eclipse.org/…`), so its own rules — HTTPS only, the install catalog's host list — run
  as they do for a user; the client rewrites `https://host/path` to the loopback server only after that.
  It can answer with a body, a status, a redirect, a transfer cut off part-way, or a body held until a
  latch is released, and it records what was requested.
- **`io/TestArchives`** builds zips and tarballs in memory, including entries no honest archive has
  (`..` segments, absolute names, links that point out of the tree).
- The services take the client through a package-private constructor and expose a synchronous form of
  their worker job (`installSync`, `fetchSync`, `installFromUrlSync`) so the pure lane needs no toolkit.
  `InstallTestAccess` / `PluginTestAccess` hand those seams to tests in other packages.
- Tarball extraction is the system `tar`'s, not Editora's. `InstallServiceTarTest` asserts only what must
  hold for both GNU tar and bsdtar — nothing outside the install folder is created or changed — and is
  disabled on Windows.
- Never trigger an npm/pip/toolchain install step from a test: those run the real package manager.

## JDK compatibility lanes

CI compiles and tests the project twice: with the supported Temurin JDK 25 baseline and with
Oracle JDK 27, using each JDK's matching `--release`. Oracle supplies the Java 27 GA build while
Temurin 27 binaries are not yet available. The JDK 27 lane is a blocking forward-compatibility
gate; release packaging remains on JDK 25 until the native five-platform matrix has been
qualified.

Formatting is a separate JDK 25 job. Palantir Java Format currently reaches into javac internals
that changed in JDK 27, so the two build lanes skip Spotless while the dedicated job preserves the
same formatting gate. Local `mvn verify` on the supported JDK 25 baseline remains the complete
one-command check.

## Coverage

`mvn test` runs the JaCoCo agent and writes `target/site/jacoco/index.html` (+ `jacoco.xml`).
`mvn verify` additionally runs a JaCoCo **`check`** that enforces a **line-coverage floor** per
package, and per class where a package is too large for its own number to protect one class. The
`jacoco-check` execution in `pom.xml` is the source of truth; `BuildHygieneTest` fails when the
table below and the pom disagree.

Measured on master d29174057 (CI run 44017533497, 2026-11-17) the full suite covers 91.4% of lines,
91.1% of methods and 79.1% of branches. The build as a whole may not fall below **0.90 lines, 0.90
methods and 0.79 branches**. The pure suite alone (`-DexcludedGroups=fx`) covers under half of that,
which is all the Windows lane exercises.

Every package of 300 lines or more has its own line floor (Pauta QUAL-03), measured on the same run.
The thirteen packages that got their first floor on 2026-12-10 were measured on the four `master`
runs up to aa56fea44 instead, taking each package's lowest; between those runs a package moved by half
a point at most:

| Package | Floor | Measured |
|---|---|---|
| `cron` | 0.96 | 99.7% |
| `systemd` | 0.96 | 99.6% |
| `csv` | 0.95 | 98.2% |
| `text` | 0.95 | 96.9% |
| `base` | 0.94 | 97.5% |
| `diff` | 0.94 | 97.6% |
| `editops` | 0.94 | 95.9% |
| `editor.http` | 0.94 | 97.2% |
| `editor.minimap` | 0.94 | 97.2% |
| `editor.structured` | 0.94 | 97.9% |
| `editor.todo` | 0.94 | 97.5% |
| `format` | 0.94 | 97.9% |
| `macro` | 0.94 | 97.4% |
| `command` | 0.93 | 96.9% |
| `config` | 0.93 | 95.4% |
| `editor.highlight` | 0.93 | 96.5% |
| `fold` | 0.93 | 96.2% |
| `jstools` | 0.93 | 96.4% |
| `markdown` | 0.93 | 96.4% |
| `mcp` | 0.93 | 95.2% |
| `office` | 0.93 | 96.9% |
| `review` | 0.93 | 96.7% |
| `run` | 0.93 | 94.0% |
| `template` | 0.93 | 95.9% |
| `test` | 0.93 | 96.8% |
| `todo` | 0.93 | 96.6% |
| `agent` | 0.92 | 95.5% |
| `completion` | 0.92 | 95.3% |
| `config.migration` | 0.92 | 95.8% |
| `coverage` | 0.92 | 95.9% |
| `doctor` | 0.92 | 95.1% |
| `editor` | 0.92 | 95.5% |
| `editor.completion` | 0.92 | 95.1% |
| `git` | 0.92 | 95.7% |
| `github` | 0.92 | 95.0% |
| `logviewer` | 0.92 | 95.5% |
| `lsp` | 0.92 | 93.0% |
| `editor.*` | 0.91 | each sub-package on its own, a new one included; those measured higher have their own row |
| `editorconfig` | 0.91 | 94.1% |
| `index` | 0.91 | 94.4% |
| `search` | 0.91 | 94.5% |
| `structured` | 0.91 | 94.7% |
| `sync` | 0.91 | 94.2% |
| `build` | 0.90 | 93.9% |
| `pdf` | 0.90 | 93.9% |
| `typst` | 0.90 | 93.7% |
| `install` | 0.89 | 90.0% |
| `maven` | 0.89 | 92.5% |
| `snippet` | 0.89 | 92.4% |
| `ui` | 0.89 | 90.0% |
| `browser` | 0.88 | 91.0% |
| `collab` | 0.88 | 91.9% |
| `plugin` | 0.88 | 91.9% |
| `vim` | 0.88 | 91.3% |
| `dap` | 0.87 | 90.2% |
| `history` | 0.87 | 90.5% |
| `mermaid` | 0.87 | 90.8% |
| `print` | 0.87 | 90.0% |
| `toolchain` | 0.87 | 90.8% |
| `web` | 0.87 | 90.5% |
| `process` | 0.86 | 88.5% |
| `recovery` | 0.86 | 89.2% |
| `vfs` | 0.86 | 89.9% |
| `crypto` | 0.85 | 88.2% |
| `io` | 0.84 | 87.4% |
| `ai` | 0.83 | 86.7% |
| `harness` | 0.83 | 86.8% |
| `terminal` | 0.83 | 86.8% |
| `collab.net` | 0.82 | 85.7% |
| `claudecli` | 0.79 | 82.8% |
| `deploy` | 0.79 | 82.3% |
| `mcp.ide` | 0.75 | 78.8% |
| `perf` | 0.75 | 78.7% |
| `dap.jvm` | 0.74 | 77.5% |
| `activity` | 0.68 | 71.5% |
| `com.editora` | 0.60 | 63.3% |
| `secrets` | 0.60 | 63.0% |
| `container` | 0.50 | 53.8% |
| `ui.WindowCommandRegistrar` (class) | 0.95 | 98.6% |
| `ui.LspCoordinator` (class) | 0.90 | 92.2% |

- Each floor is the measured level **less three points, rounded down** to two decimals — a regression
  net, not a target. A floor set earlier that is still higher stays where it is: a floor never goes
  down. Some of those now sit closer than three points (`ui` 0.89 at 90.0%, `install` 0.89 at 90.0%,
  `lsp` 0.92 at 93.0%); a drop there fails the build sooner. The one exception is a package whose
  code moves out: `com.editora` went from 0.68 to 0.60 on 2026-12-10 when its well-tested `Os`,
  `AppInfo` and `PautaConformance` moved to `base`, leaving start-up (`App`) behind. `base` took the
  coverage with it: it holds them at 0.94 (97.5% on master aa56fea44).
- `editor.*` holds every editor sub-package, so a new one starts with 0.91; a sub-package measured
  higher is listed again with its own floor, and the higher of the two applies.
- Packages under 300 lines have no floor of their own (they still count towards the build's totals).
  The exception is a package that receives code from a floored one, as `base` (161 lines) did: it
  gets a floor so the move does not leave that code ungated.
- `browser` (the ADE's browser, 2026-12-10) was measured locally when it was added, with Chrome 158 for
  `ChatBrowsersChromeTest`; most of its lines run only against a real Chromium, which CI's Linux runners have.
  Take its number from the next CI run.
- Branch coverage is the counter with room left. What remains is mostly the null/absent halves of
  compound conditions, stale-reply guards, and failure arms with no boundary to inject the failure at.
  Lines that cannot run in a test at all are native file choosers and drag-and-drop, real printing,
  OS-specific code, and anything that would start an external program.
- The command-registrar class floor is held up by `CommandSweepFxTest`. If it drops, the sweep has
  stopped reaching commands.

### Coverage floors: the ratchet

When a package's coverage rises, raise its floor so the gain cannot slip away unnoticed:

1. Take the coverage of the latest green `master` run of `ci.yml` (the build job puts the seven shards
   together): `gh run list --branch master --workflow ci.yml`, then
   `gh run download <id> -n jacoco-report` and read `jacoco.csv` (sum `LINE_COVERED` and `LINE_MISSED`
   per `PACKAGE`). Nothing has to run locally.
2. For each package of 300+ lines, the floor is the measured ratio less 0.03, rounded down to two
   decimals. Raise any floor that is now lower than that; never lower one. A package that has grown
   past 300 lines gets its first floor the same way.
3. Move the package to the `<rule>` of its new value in the `jacoco-check` execution of `pom.xml`, and
   update its row in the table above (`BuildHygieneTest` fails when the two disagree).
4. To check the new floors against that run before pushing, download its `classes` artifact and the seven
   `test-shard-N` artifacts, join their `jacoco-shard-N.exec` into `target/jacoco.exec`, put the classes
   in `target/classes`, and run `mvn jacoco:check@jacoco-check`, as CI's build job does. No test runs.

**What the report leaves out.** CI measures on Linux, so code that only Windows can run would sit uncovered under its
package's floor. One class is left out of JaCoCo for that reason: `browser.WindowsPipeNative`, the ADE browser's
kernel32 launcher (FFM), measured on Windows instead (docs/ade-browser.md, "As built (D7)"). Its pure layouts stay in
`WindowsPipeLaunch`, measured here. `BuildHygieneTest` fails if an exclusion is added for code that is not
Windows-native.

CI writes the two totals to the job summary and uploads the HTML report from the JDK 25 lane as the
`jacoco-report` artifact.

The dev loop (`mvn javafx:run`/`compile`) is unaffected; the check runs only at `verify`.

### Skipped tests are checked

A test guarded by an assumption reports "skipped" when its tool or filesystem feature is missing, so a
runner that loses the tool stays green while the feature goes untested. After the Linux lanes run,
`scripts/ci/CheckSkips.java` compares every skipped test with `scripts/ci/expected-skips-linux.txt` and
fails on one that is not listed. To run it locally after `mvn test`:

```
java scripts/ci/CheckSkips.java target/surefire-reports scripts/ci/expected-skips-linux.txt
```

If you add a test that legitimately skips on the runner, list it there with the reason. If it skips
because the runner lacks a tool, prefer installing the tool in `ci.yml`, as is done for ripgrep.

## Script tests

The scripts under `scripts/` need only the JDK (and bash for the Linux-only shell scripts). The Java
ones are ordinary source files run by the JDK's source launcher (`java scripts/ci/ShardTests.java …`):
the source root is `scripts/`, each file's package is its directory, and they share small helpers in
`scripts/lib` (a JSON reader and writer, process and scratch-directory helpers). They have their own
tests — `*Test.java` files beside them, run by the `scripts` CI job (not by Maven) through a minimal
runner in `scripts/lib`, so nothing is built and no test library is needed:

```
java scripts/lib/RunTests.java              # every script test
java scripts/lib/RunTests.java release ci   # only the classes whose name starts with these
```

A test method is a no-argument method annotated `@lib.Test`; each runs on a fresh instance (the
constructor is the set-up, `AutoCloseable.close` the tear-down), with the assertions of `lib.Assert`.
`Assert.assumeTrue` skips a test, or every test of a class when called from its constructor.

They run the real shell scripts against throwaway directories: the tarball installer in user mode and,
through `--destdir`, in system mode; the `.deb` `postinst`/`postrm` against a scratch root
(`DPKG_ROOT`); `build-appimage.sh` with a stand-in `curl` (so the verify-before-run logic is tested
without the network); and the release-asset manifest. The Java side has matching guards in
`com.editora.packaging` (`ReleaseSupplyChainTest`, `BuildHygieneTest`, `NoticeCoverageTest`,
`SshdModuleDescriptorTest`, `WindowsFileAssociationsTest`) that read the workflows, the pom and the
packaging files as text.

CI runs in two tiers. **`ci.yml`** is the fast lane, about ten minutes: formatting, the whole suite on
Linux (seven shards, coverage floors) and the scripts' own tests. It runs on every pull request and every
push to `master`, and two of the three checks `master` requires come from it (the third, `Risk review`, is
`risk-review.yml`'s; see [risk review](#risk-review)). **`full-tests.yml`** holds the rest:
the pure suite (`-DexcludedGroups=fx`) on `windows-latest` and `macos-15`, the FX suite (`-Dgroups=fx`) on
`macos-15` in six shards, the FX classes tagged `windows-fx` (`-Dgroups=windows-fx`) on `windows-latest`,
the probes against real tools (JDT LS and java-debug, the TypeScript
server and js-debug, a terminal on an SSH host and in a container), and the
[packaged-app smoke test](#packaged-app-smoke-test). It runs once a day on `master`, on a
pull request labelled `full-ci`, on demand (`gh workflow run full-tests.yml --ref <branch>`), and before
every release, whose preflight requires it to be green on the tagged commit ([release](release.md)).
None of it is a required check: a failure on `master` is fixed forward with a new pull request.

Label a pull request `full-ci` when the change is likely to behave differently on Windows or macOS (paths,
line endings, process spawning, keychains, fonts, key modifiers) or touches the terminal, a language
server or a debug adapter. Until 19 October 2026 every pull request ran all of it; each job takes about
ten minutes, but with five macOS runners for the account and several pull requests open at once a run took
13 to 35 minutes, and every merge waited for the slowest macOS shard.

The whole FX suite takes about two hours on a 2-vCPU Windows machine, so CI runs only a slice of it there: the
classes tagged `@Tag("windows-fx")` beside `@Tag("fx")` (`FxTestTagsTest` checks that every one has both), the
ones that touch paths, Git, processes, sessions and the terminal, chosen from the 55 that failed on Windows before
#1815 (without the command and named-controls sweeps, 11 minutes there, which run every day on Linux and
macOS). Tag a new FX class `windows-fx` when what it tests behaves differently on Windows, and keep the job under
about 25 minutes. To run the slice or the whole FX suite on a Windows machine: `mvn test -Djacoco.skip=true
-Dgroups=windows-fx` (or `-Dgroups=fx`). The FX suite on Windows fails for reasons Linux never shows. A test that ends right after a save or an open used to
fail to delete its `@TempDir`: the `git` the editor starts to ask about the folder runs *in* it, and Windows cannot
delete a process's working folder. Every `@TempDir` is now deleted by `testkit/PatientTempDirDeletion` (the
default in `junit-platform.properties`), which tries again for ten seconds; a folder still held after that is a real
leak. A terminal shell left in a folder holds it the same way, for good: close it first. Git for Windows checks files
out with CRLF (`core.autocrlf=true` system-wide): a test repository that compares bytes sets `core.autocrlf
false`. Paths in expected strings are built with `Path.of(…).toString()` or `File.separator`, a session file a
test writes escapes them (`FxTestSupport.json`), `<`, `>`, `"`, `:` and newlines are not allowed in a Windows file
name, `java` is `java.exe`, and a folder made unwritable for a test needs `testkit/UnwritableDirs` (a deny ACL;
Windows ignores a folder's read-only flag). A test that needs `/bin/sh` runs a JVM instead where it can
(`OutputPumpContractFxTest`), and is `@DisabledOnOs(WINDOWS)` only when the feature itself is POSIX-only.

A Map FX test that fails only on macOS is often font metrics: the Map measures its columns in the UI font CSS gives
it, so a column, and everything placed from it, is a few pixels narrower on macOS than on Linux. Reproduce it on
Linux by giving the test's `ProjectMapView` a narrower installed family, e.g. `view.setStyle("-fx-font-family:
'Carlito';")` (how the trail-note placement failure behind `ProjectMapTrailNote.viewsRoomPan` was found: the card
stood 242 px from the edge instead of 259, short of the note's 256).

**Locally,** run `mvn spotless:apply`, the tests for what you changed (`mvn -Dtest='Foo*Test' test`) and
the [guard tests](#guard-tests) (`mvn test -Dgroups=guard`), not the whole suite: CI's seven shards run it
in about ten minutes, and several sessions share this machine.

**Do not wait for a run.** Open the pull request and go on to the next task, in a new worktree; look at
the checks when a step of that task is done. `master` requires `Build & Test (JDK 25)`,
`Format (JDK 25)` and `Risk review` but not an up-to-date branch, so a pull request with auto-merge armed
(`gh pr merge <number> --merge --auto`) merges by itself when they pass. In the week to 12 November 2026 a
pull request took 1.7 runs on average, about 23 minutes of CI, and 35 of 188 pull-request runs failed.

Remote development is checked against real SSH servers by `RealSshdProbeFxTest`, an opt-in probe that CI
skips. The `Remote probe` workflow runs it against macOS's own sshd on `macos-15` and against dropbear on
`ubuntu-latest`, by hand or on a push to a `probe/**` branch; locally, run it against a private `sshd` or
dropbear on localhost ([remote](subsystems/remote.md)).

On Linux the suite runs as seven shards, each on its own runner (the `tests` job in `ci.yml`), because in
one JVM on one runner it took 15 minutes and grew with every pull request. `scripts/ci/ShardTests.java`
deals the test classes out: it lists the files under `src/test/java` that Surefire would pick by itself
and gives each shard the same share of the time, not of the classes: the longest class first, each to
the shard with the least so far, the `*FxTest` classes dealt separately from the rest. A run waits for its
slowest shard, and dealt by name one shard of four carried 95 seconds of tests more than the average. The
first run with six shards took 10.5 minutes where the median had been 14. The seventh came in December
2026, after a shard ran into the Test step's 17 minutes: evenly dealt, six shards had grown to about 520 seconds of
tests each, and with about 175 seconds of compiling and start-up, one class swinging between runs as
`CommandSweepFxTest` does (60 to 195 seconds) brought a shard to the 14-minute thread dump. Seven carried 401 to
506 seconds on their first run. A
shard runs `test` with its list as Surefire's `includesFile`; the `build` job (the check `master`
requires, "Build & Test (JDK 25)") then fails if any shard failed, checks that every test class has a
report (`ShardTests.java check`), checks the skips, joins the seven JaCoCo data files and applies the
coverage floors. It compiles nothing: shard 1 uploads its `target/classes`, and the job runs the two
JaCoCo goals by name (`mvn jacoco:report@jacoco-report jacoco:check@jacoco-check`), which takes seconds
where `mvn -DskipTests verify` took two minutes. To run one shard locally, and to see what each is
expected to take:

```
java scripts/ci/ShardTests.java list 2 7 > target/shard-includes.txt
mvn -Dsurefire.includesFile=target/shard-includes.txt test
java scripts/ci/ShardTests.java loads 7
```

The durations are in `scripts/ci/test-timings.txt`: the classes that take a second or more on a Linux
runner, about 400 of 2,500, which are nine tenths of the time. A class that is not listed counts as 0.1
seconds, so a new class needs no line and a stale file costs only balance. Each shard prints the expected
loads (the "List this shard's test classes" step); when they have drifted from what the shards take, or
after a slow class is split or sped up, write the file again from a green run on `master`:

```
gh run download <run-id> --pattern 'test-shard-*' --dir target/ci-reports
java scripts/ci/ShardTests.java timings target/ci-reports/test-shard-*/surefire-reports > scripts/ci/test-timings.txt
```

After its tests each shard checks its time (`ShardTests.java budget 600 target/surefire-reports`, the "Check this
shard's test time" step): its total and its ten slowest classes go to the run's summary, and the run gets a
warning when the shard's tests took over 600 seconds, which puts the Test step a minute short of its thread dump,
or when a class took over twice its line in the timings file and 30 seconds more. Either warning means
something to do: refresh the timings when the shards are uneven; otherwise find out why the class got slower
(a test class that leaves a window showing slows every class after it in the JVM, which is why
`WindowsLeftShowing` fails such a class), make the slowest classes faster, or add a shard. It never fails the
run, since one class takes up to three times as long on one run as on another.

Dependencies come from the Maven cache that `.github/actions/maven-cache` restores, so a run should fetch little
from Maven Central. Its key is a kind and the hash of `pom.xml` and `.mvn/`; a miss falls back to the newest
cache of that kind, so a pom change costs only the artifacts it adds, and only master saves, so every branch and
pull request reads the same few caches. A cache is saved once per key, by the first job to finish, so the Format
job (which needs only Spotless) is a kind of its own: when it shared the test jobs' key it saved 20 MB of the
77 MB they need, and every Linux test job fetched the rest on every run. setup-java's own cache (`cache: maven`)
restores an exact key or nothing: until December 2026 every pom change, and every pull request against
`feat/ade`, started all ten jobs empty at once, and Central answered 429 (decision record
[0022](decisions/0022-maven-cache-with-a-fallback.md)). What is still fetched is retried: `.mvn/maven.config` gives Maven
Resolver five tries and adds 500, 502 and 504 to the answers worth retrying (429 and 503 by default); a
connection reset or closed before an answer is retried already. A transfer cut off mid-body is not.
When Central still refuses, the Maven jobs of `ci.yml` and `full-tests.yml` take the file from Google's mirror of
Central (`.github/actions/maven-central-fallback`, decision record
[0024](decisions/0024-maven-central-mirror-fallback.md)); the release workflow resolves from Central alone.

A plain `mvn verify` still runs everything in one JVM. Two consequences for a test: it must not depend on
another class having run before it in the same JVM (which classes share a JVM changes whenever a test
class is added), and a new test class needs a name Surefire's defaults match (`*Test`, `Test*`, `*Tests`,
`*TestCase`) or it runs nowhere.

The macOS FX job is split the same way, into six shards (`list n 6`, with `-Dgroups=fx` picking the FX
tests out of each list), and each of those runs two test JVMs on its runner (`-DforkCount=2`). It deals by
macOS durations (`--timings scripts/ci/test-timings-macos-fx.txt --forks 2`, refreshed from the shards'
uploaded reports; the commands are in `ShardTests.java`): by the Linux ones, one of three shards ran five
minutes longer than another and hit its 26-minute timeout on a slow runner in December 2026. Shard 1's
run-alone step counts against its share. On the Linux runner
two JVMs gained little (16:34 to 13:25), which is why it is sharded across runners instead.

Sharing the cores is also what shows a test that reads the result of background work without waiting
for it, or that assumes which of two threads gets there first. The ones found that way, all fixed, are
worth reading before writing a similar test: `LspCoordinatorDiagnosticsFxTest` (read a Run scan before it
landed; `settleRunScan()`), `SettingsSyncPageFxTest` (a real bug: a later refresh rewrote a message),
`MarkdownPreviewFxTest` (counted the first slice of the preview after later slices had been built: count
it in the FX turn that shows it), `HistoryServiceCallbackFxTest` (a publication finished before the
garbage collection it was meant to race: hold the FX thread), `LocalHistoryRecordRestoreFxTest` (a
collection resets the store's permissions and so repaired the store the test had broken: let the first
one run before breaking it) and `FileWorkflowSaveLifecycleFxTest` (the tab-open "changed on disk?" check
answered with Keep Mine). To look for more, run `mvn -DforkCount=4 verify`, or pin a run to one core with
`taskset -c 0` and, in a local change you do not commit, slow the test thread down where a test waits.

A new push to a pull request cancels the run in progress for the previous push, and every test job
uploads `target/surefire-reports` as an artifact (the Linux shards always, the other lanes when they fail).

## Mutation testing

Line coverage says a test ran a line, not that it checked what the line does: a test with no real assertion
raises coverage all the same. PIT measures the second. It makes small changes to the compiled code (a `<` becomes
`<=`, a return value or a call is dropped, a condition is forced) and runs the tests against each one. A change
no test notices "survives", and every survivor is a line whose behaviour nothing pins down.

It runs on the packages where a bug loses or corrupts text, the `mutation` profile in `pom.xml`: `editops`,
`text`, `diff`, `config.migration`, `io`, `history`, `recovery` and `sync`, with their pure tests only (no `fx`
group). `.github/workflows/mutation-nightly.yml` runs it every night on master; it is far too slow for a pull
request (18,322 mutants, 25 minutes on 4 threads of a developer's machine on 27 December 2026).
`scripts/ci/MutationFloors.java` then holds each package's **test strength** (caught mutants over the ones a test
runs) to its floor in `scripts/ci/mutation-floors.txt`. A night below a floor fails, GitHub mails it, and the
`pit-report` artifact's HTML names each survivor by file and line.

| Package | Mutants | Strength (29 Nov 2026) | Floor |
|---|---|---|---|
| `config.migration` | 572 | 80.5 % | 77 % |
| `diff` | 1,585 | 77.6 % | 74 % |
| `history` | 770 | 74.4 % | 71 % |
| `editops` | 10,276 | 73.8 % | 70 % |
| `recovery` | 353 | 72.7 % | 69 % |
| `sync` | 586 | 70.5 % | 67 % |
| `text` | 3,409 | 70.2 % | 67 % |
| `io` | 1,046 | 68.3 % | 65 % |

The floors are a ratchet like the coverage floors: raise one when a package's tests get stronger
(`java scripts/ci/MutationFloors.java measure target/pit-reports/mutations.xml` prints three points below today),
never lower one without the reason in the pull request. To run it on one package while writing its tests:

```
./mvnw -Pmutation -Djacoco.skip=true -Dpit.threads=2 test-compile org.pitest:pitest-maven:mutationCoverage \
    -DtargetClasses='com.editora.diff.*' -DtargetTests='com.editora.diff.*'
```

and open `target/pit-reports/index.html`. A survivor is worth a test when the behaviour it changes matters; some
are equivalent (the change cannot be observed) and stay.

(`-Dpit.dryRun=true` stops after the coverage stage, in under a minute: enough to check a change to the profile.)

PIT starts JVMs of its own, with the `jvmArgs` of the profile and nothing of surefire's `argLine`
(`parseSurefireArgLine` is off). The run stops at `test-compile`, so a file a later phase builds, such as the test
agent's jar, is not there: from 15 to 27 December 2026 every night failed on that with `MINION_DIED`.
`BuildHygieneTest` holds it.

**Keep a slow test out with `@Tag("no-mutation")`.** PIT runs a test again for every mutant it covers that no quicker
test catches, so one long test over much-used code can cost more than all the others: `IndentWindowTest`'s 25-second
comparison covered 1,850 mutants and made up three quarters of the worst-case time, and most nights were cancelled at
the job's two-hour limit. The tag leaves the test in every other run. Use it only for a test that catches little
here, and check the package's strength before and after.

## Packaged-app smoke test

Every test above runs on the class path. [`scripts/ci/SmokeApp.java`](../scripts/ci/SmokeApp.java) runs what
ships: a `-Pdist` app image, with its jlinked runtime, native launcher and AOT cache. It starts the image with a
throwaway config (`--config-dir`), `HOME` and `user.home`, so nothing touches `~/.editora`, and walks it through
one ordinary session:

1. the project and its file open, and the file is painted;
2. real key presses in the editor (letters, digits, punctuation, BackSpace, Return), read back from the buffer;
3. Find: the Find bar takes a typed word and Enter selects the match;
4. save, then the bytes on disk are compared;
5. a project search finds the saved text;
6. a terminal tab opens, runs `echo … > file` typed into it, and closes, its shell gone;
7. Quit, the question answered with the keyboard; the app must exit 0.

It fails on a step that does not finish in time (the whole session has four minutes), on a non-zero exit, and
on any `SEVERE` record, uncaught exception or stack trace in the app's output or session log. It drives the app
through the loopback MCP server, enabled in the fresh config with its approvals off (the same settings
`scripts/nativeimage/AppProbe.java` uses), for commands and for reading the buffer back; `xdotool` sends only
the key presses MCP cannot. It catches what the class-path suites cannot: a module jlink left out, a class
missing from the image, a keypress that throws in the linked app, a broken pty native, a save that does not
land.

It runs in `full-tests.yml` (job `packaged-app-smoke`: daily, `full-ci`, before a release), not on every pull
request: building the image takes a few minutes, the session about ten seconds. A failed run uploads
`packaged-app-smoke-logs`: `app.log` (the app's output), `editora-session.log` and a screenshot
(`failure.png`, taken with AWT's `Robot` from the X display). It also prints the state at the failure: the
focused window, the open tabs and files, the file's text and whether it is dirty, the selection, and the shells
under the app, so a step whose typed keys went astray says where they went. To run it
locally (Linux, with `xvfb-run` and `xdotool` installed):

```
mvn clean -Pdist -DskipTests -Djpackage.type=APP_IMAGE package
xvfb-run -a java scripts/ci/SmokeApp.java target/dist/Editora
```

`--work DIR` (a new or empty directory) keeps the session's files where you want them; otherwise it uses a new
temporary directory and prints its path. Under a real display, drop `xvfb-run`: the keys go to whatever window
has the focus, so leave the machine alone while it runs.

## Property tests

A few randomized model-based tests compare what the code does with what a plain model says it should do, over
generated cases nobody thought to write down. No library: each case is built from one `SplittableRandom` seed
by `com.editora.testkit.PropertyRuns`, which runs a fixed list of seeds by default (so CI runs the same cases
every time), shrinks a failing case by dropping operations while it still fails, and prints the seed, the whole
operation list and the shortest failing one.

| Test | What is checked against what model |
|---|---|
| `editops.LineEditsPropertyTest` | `LineOps` (duplicate / move line and lines), `LineCommands` (delete line, insert line above, select line, indent / outdent lines), `MultiTab.plan` running them and typing at several carets, `WholeDocumentEdit`, `CaretPlans.splitIntoLines`, against a list of lines: text, selection and carets |
| `editor.undo.UndoRedoPropertyFxTest` (`fx`) | the buffer's undo manager (`CompletionUndoFactory.forDocument`, `CompletionUndoManager` spans and completion groups) on a `CodeArea`: random edits, multi-range edits, groups, undos and redos against the list of texts the document had; and, with merging on, undo all gives the original and redo all the final text |
| `ui.SaveReloadPropertyTest` | open (`decodeLossless`, `InitialDocument.ofText`), edit, Convert Line Endings, save (`MixedLineEndings.decide`, `LineEndings.apply`, `SaveEncoding.plan`, `AtomicFileWrite.writeDocument`) and reopen, for LF / CRLF / CR / mixed files, with and without a BOM, UTF-8 / UTF-16 / Latin-1, empty and very long lines: the text, line ending and charset survive, and an unedited file is written back byte for byte |
| `vim.VimEditsPropertyTest` | Vim mode's `x`, `dd`, `yy`, `p`, `P`, `0`, `$`, `h`, `l`, `j0`, `k0`, `gg` against lines, a cursor and the unnamed register (Vim 9 semantics) |

Together they add about two seconds to a run once the project is compiled (the FX one most of it).

```
mvn test -Dtest='*PropertyTest,*PropertyFxTest'                         # the default cases
mvn test -Dtest=LineEditsPropertyTest -Deditora.propertySeed=<seed>       # replay one case
mvn test -Dtest=LineEditsPropertyTest -Deditora.propertyCases=20000       # explore longer
mvn test -Dtest=LineEditsPropertyTest -Deditora.propertyBase=7            # another set of seeds
```

`-Deditora.propertySeed` runs only the case with that seed (the number a failure printed), `-Deditora.propertyCases`
runs more cases than the test's default, and `-Deditora.propertyBase` derives the seeds from another base. The undo
test also prints each step with `-Deditora.propertyTrace=true`.

When a property finds a bug, its minimal case becomes an ordinary test next to it (`UndoPropertyFindingsFxTest`,
`MultiCaretLineCommandOverlapTest`, the cases named in `LineOpsTest`, `MultiTabTest` and `VimEngineTest`); one that
is not fixed yet stays `@Disabled("bug: …")`, and the generator leaves that case out with a comment naming the
test, so the property stays green on everything else. A new operation is one more case in the test's `Kind`;
operations take their positions modulo the text length, so any sub-list of a case is still a case and shrinking
works.

## What to test for a typical change

- A pure helper → a dedicated `*Test` with positive/negative/edge cases (front matter, empty,
  null, multi-byte, …).
- A config-schema change → a migration test if it's not additive-identity; otherwise the
  round-trip is covered by the read path.
- New i18n keys → `MessagesTest` already enforces parity across every catalog and command/desc pairing;
  just keep the catalogs complete.
- Controller-visible behavior → a `@Tag("fx")` test via `FxWindowFixture` if it can't be reduced
  to a pure helper.
- A change on a hot path → `PerfBudgetFxTest` must stay green, and the pull request carries a
  `perf-ab.sh` table ([per-change check](performance.md#per-change-check)). A fix for a slowdown or a
  leak pins it with a count (frames, allocation, reachable objects), never a time.

## Live Java editing probe

`JdtlsTypingProbeTest` is opt-in and uses the production session, initialization capabilities, and
completion mapper with a temporary Maven project. It covers basic/member completion, expected-type
contexts, overrides, method references, incomplete generics/calls, signature help, and resolved imports.
It prints sync, server, and mapping/ranking timings. It does not require a private fixture or fixed
Homebrew installation:

```
mvn test -Dtest=JdtlsTypingProbeTest -Dgroups=probe -Dlsp.java.probe.command=/absolute/path/to/jdtls
```

Use JDK 25 and a current JDT LS. Project readiness is checked through completion, not a fixed startup
sleep. The probe waits for its server process to exit before JUnit deletes the temporary workspace.
It reports known server gaps separately; add `-Dlsp.java.probe.strict=true` to fail on the reproduced
same-file type/import conflict when evaluating a JDT LS upgrade. See
[Java interactive editing](subsystems/java-editing.md) for the conflict and the other limits.
For the full client pipeline, add `-Deditora.completion.trace=true` to the editor JVM or to
`JavaTypingCompletionFxTest`; timings contain stage names and durations, never source text.

## jdtls upgrade probe

`JdtlsUpgradeProbeTest` measures the jdtls behaviours Editora's code depends on and that a new milestone
could change: the code actions `extendedClientCapabilities` adds at a field, the inlay-hint range that
reaches past the last line (#715), and every `java/…` request Editora sends without a capability to check.
It also checks that the `workspace/executeCommand` ids Editora gates on are still advertised. It creates its
own Maven project. Run it against the new tarball before bumping `InstallCatalog.JDTLS_VERSION`:

```
./mvnw test -Dtest=JdtlsUpgradeProbeTest -Dgroups=probe -Dlsp.probe=true -Dlsp.probe.jdtls=/path/to/jdtls/bin/jdtls
```

The other `Jdtls*ProbeTest` classes look for jdtls under `~/.editora/plugins/lsp/java`. To run them against an
unpacked tarball without touching your own install, point `user.home` at a folder holding
`.editora/plugins/lsp/java` (and `.editora/plugins/dap/java` for the debug probes) and keep the real Maven
repository: `-Duser.home=/tmp/probe-home -Dmaven.repo.local=$HOME/.m2/repository`.

`JavaProjectEditingProbeTest` proves sibling-module resolution in generated two-module projects before
running chained completion in a 75 KB source file and repeated structural/import edits. Project and
Eclipse workspace must be siblings: putting the workspace inside the project prevents Maven import.

```
mvn test -Dtest=JavaProjectEditingProbeTest -Dgroups=probe -Dlsp.java.probe.command=/absolute/path/to/jdtls -Dlsp.java.probe.rounds=50
mvn test -Dtest=JavaProjectEditingProbeTest -Dgroups=probe -Dlsp.java.probe.command=/absolute/path/to/jdtls -Dlsp.java.probe.project=gradle -Dlsp.java.probe.gradleHome=/absolute/path/to/gradle
```

Both use the production lifecycle-joining default. For a controlled regression comparison with the
Python `jdtls` launcher, add `-Dlsp.java.probe.join=false`; the old configuration can fail ordinary
import-preservation assertions. `-Dlsp.java.probe.strict=true` additionally asserts the known same-file
name-conflict case. These probes print generated fixture source on failure, never user project text.

### Sustained typing and large-file measurements

`scripts/probes/JavaTypingStudy.java` copies real projects to a new output directory and snapshots the
compiled runtime, so ongoing builds cannot change a running study. It never edits the source project.
First run `mvn test` on JDK 25 to compile the probes and generate the dependency classpath, then:

```sh
java scripts/probes/JavaTypingStudy.java \
  --maven-project /path/to/Editora --gradle-project /path/to/RichTextFX \
  --jdtls /path/to/jdtls --java-home /path/to/jdk25 \
  --gradle-java-home /path/to/jdk21 --output /tmp/java-typing-study --seconds 1800
```

`--projects maven` or `--projects gradle` studies one project only. The study's output goes to
`study.log` in the output directory, which must not exist yet.

The current readiness assertions are specific to these two projects: `EditorBuffer.getArea` and
`CodeArea.getText` must resolve. Adapt those assertions and the source location for other projects.
The Gradle wrapper must support the selected Gradle JVM, which is independent of JDT LS's JVM.
The probe supplies the open project root explicitly; selecting only a child module does not prove
that the parent build and sibling dependencies loaded.

The study fires JavaFX typed/pressed events, accepts items with arrows/Enter, edits snippet arguments,
waits for resolved imports, and exercises backspace/chaining. Every fourth round adds 178,890 characters
of generated fields. Startup is measured separately; `--seconds` is split across the selected projects.
Stage samples include dispatch, key handler, protocol, mapping/filtering, popup model, and JavaFX pulse
intervals. These headless pulse intervals are **not** painted desktop frame latency. The selected rank
is logged across repetitions without changing server relevance. `--typing-mode macro` compares the
editor's macro replay path with the default physical-event path. Failures include a bounded history
of requests, cancellations, result sizes and the generated caret paragraph; normal CI does not run
these long probes.

`JavaEditingCostProbeTest` is an opt-in standalone runner for 16 KB–4 MB source snapshots and sync diffs.
Use the same JavaFX/classpath arguments as the launcher with `-Dlsp.java.cost.probe=true` and main class
`com.editora.ui.JavaEditingCostProbeTest`. Run outside JaCoCo for performance measurements. Its key and
snapshot measurements intentionally separate synchronous component costs; they exclude server time,
transport and subsequent layout/highlighting pulses.

The [study evidence](../artifacts/java-editing-study/README.md) records methodology and limitations.
The [standalone import reproduction](../artifacts/java-editing-study/jdt-import-conflict/REPORT.md)
uses only Python and JDT LS, independently of Editora.

## Optional cross-runtime editor gate

The [StaticFX experiment](native-image-staticfx.md) adds `-Peditor-probe`, a standalone workload
using the production `EditorBuffer` on HotSpot and Native Image. It covers generated 100 KiB–10 MiB
documents, multi-caret undo, syntax/style staleness and viewport geometry. It is not part of the default
JUnit run; native success does not replace `mvn verify`. See that guide for exact commands and limits.

## Flaky tests in CI

CI runs a failing test again, twice at most (`-Dsurefire.rerunFailingTestsCount=2`). One that then passes is a
flake: `scripts/ci/ReportFlakes.java` lists each in the job summary and as a warning on the run. The pull-request
build fails when more than five tests needed a rerun (`--budget 5`): green runs on `master` had 0 to 3 in November
2026, so more than five means a change made tests racy. The cross-platform lanes in `full-tests.yml` report
without a budget, as macOS and Windows runners are noisier.

### Every flake gets fixed

A flake is a bug, in the test or in Editora, and it gets fixed at its root by whoever meets it, even on a pull
request that did not touch that code. Rerunning the job, raising a timeout or disabling the test is not a fix.

1. Check the branch's merge-base first: the flake may already be fixed on `master`.
2. Read the failure for its shape. A test that fails all three surefire attempts in the same fork and then passes
   on a job rerun is held back by state in that JVM or by load, not by chance. An elapsed time of a round
   number (5.02 s, 10.1 s) means it waited out a deadline for something that never came.
3. Reproduce it: run the class about 20 times, then under load (`-T 2` next to other suites), then after the
   neighbours it ran with in CI.
4. Fix the cause, with a test that failed before (the stress run counts), in its own pull request.
5. If it will not reproduce, add output that names the cause on the next failure (keep its waits under the
   [suite-wide timeout](#the-suite-wide-timeout) so the output is printed) and say so in the pull request.

About a third of the flakes fixed in November 2026 were bugs in Editora, not in the test: closed windows held by
static callback maps, a regex that recursed per character, an unfair lock that starved tab loads, a stale cell
width after word wrap.

### Writing tests that do not flake

Each item below caused flakes that were fixed in this repository.

- **Wait for the event, not for time.** The rules are in [Waiting: tests do not sleep](#waiting-tests-do-not-sleep).
  A long deadline on a wait is the same guess as a sleep: if the test can only pass by waiting for it to run
  out, wait for something else. A bounded wait whose answer is thrown away is a sleep too (guarded).
- **Do not wait for a state that passes.** A wait only sees what is true when it looks, and a loaded runner looks
  late. A `.` that accepts a completion closes the list and, as a trigger character, opens the next one: a wait for
  "no list" passed only when it looked in between. Check a synchronous effect in the FX turn that caused it, and wait
  for the state things settle in.
- **Answer a dialog after the frame, not in it.** On macOS and Windows a resize repaints at once, so an
  `AnimationTimer` can run inside the dialog's `show()`. Closed there, `showAndWait` waits for good. Answer through
  `FxDialogs.afterThisFrame` (guarded by `DialogAnswersWaitForShowFxTest`).
- **Use a test clock for time-dependent code.** "Today", throttles, "settled for 2 s" and deadlines measured on
  the wall clock break when a test is slow or runs at midnight; inject the clock (`ListingService`'s clocks,
  `FileHistoryPanel`'s clock, `ProjectPanel.externalThrottleClockForTest`).
- **A port that must refuse** comes from `ServerPorts.free()`, not a closed `ServerSocket(0)`: another fork can
  bind the released ephemeral number.
- **Count only your own events.** A `BlockingSites` listener, a thread scan or an `OffFx.runnerForTest` sees
  every test's leftover background work; filter by site name, by your own thread, or by your own executor.
- **Do not hand blocking work to the common pool.** A fake or test that parks there starves every later test in
  the fork; use a virtual thread or an executor the test closes.
- **Read JavaFX state after layout.** A Scene that is not in a shown Stage gets no layout pulses, so cell bounds
  read there are a race; show a Stage. Caret and character bounds are cached and can be empty or stale until
  the next layout. Click and read in one FX turn.
- **Ask `Looked.onFx()`, not the toolkit**, in code that looks at the disk off the FX thread and answers from memory
  on it. A test may run `OffFx` work in place on the FX thread (`OffFxInPlace`); only `Looked.onFx()` knows it
  counts as off the thread. `WikiLinks` asked the toolkit, so a test passed only after another had filled its memory.
- **Leave nothing behind for the next test.** Tests share a reused surefire fork, so a test that passes alone
  and fails after its neighbours depends on state they left: static maps and buffers, language-server
  watchers (close managers, see `ClosedLspManagers`), windows that are never released, the common pool used
  up by waits that never end, files written outside the test's temp directory. Reset static state in the
  test's own teardown. A window left showing fails its class (`WindowsLeftShowing`): dispose every
  `FxWindowFixture` with try-with-resources, and close a stage's owned stages before it
  (`FxWindowFixture.closeOwnedWindows`), since JavaFX leaves them showing when their owner closes.
- **Wait for your own work only.** Hold or await the task the test started, not every task; another test's
  background work may still be running.
- **Make slow fakes wait on a latch** the test releases in a `finally`, not on a delay.
- **Do not assume the platform.** Temp paths contain digits and spaces; Windows closes a socket late while a
  thread is blocked in `accept()`; macOS delivers some key chords differently; Linux will not run a file
  another process still holds open for writing (start such programs with `BusyExecutable`).
- **Do not measure time to test speed.** Test the result or count the work (calls, allocations, frames); use
  a test clock (`DiskFacts.clockForTest`, `GitService.setNanoClockForTest`) for time-dependent code.
- **Stress a new asynchronous test before pushing:** about 20 runs of the class, once under load, and the
  `full-ci` label if it waits on a process, a socket or the FX thread.
