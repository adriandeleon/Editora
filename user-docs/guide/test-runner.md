---
title: "Test runner"
description: "Run and debug tests from the gutter or the Test Results window, with live results, rerunning failures, and Java, Python, JavaScript, Go, Rust and other frameworks."
category: Run & debug
order: 10
---

Part of [Build tools](/docs/build-tools).

Running a build tool's **test** task, from the tasks tree, the palette
(`test.run`), or a gutter icon, is intercepted and shown in a dedicated **Test
Results** tool window (`M-g e` in the Emacs keymap) instead of only as raw console text. The same
single process still runs, and its raw output still streams to the Output console.

The window shows a status header with pass / fail / skip counts, a progress bar,
and elapsed time, over a tree of suites and tests. Selecting a test shows its
failure message, stack trace, and captured output in the detail pane, with
**clickable stack frames**. Double-click or `Enter` on a test jumps to its
source. A right-click on a test row offers **Go to Test**, **Rerun This Test**
and **Debug This Test**; on a class row, **Go to Test Class**, **Rerun This
Class** and **Debug This Class**. The Debug entry appears where the Java
debugger is available. The same rows run from the keyboard on the selected test:
`test.goToSelected`, `test.rerunSelected` and `test.debugSelected`. The
filter buttons are `test.togglePassed`, `test.toggleFailed` and
`test.toggleSkipped`, `test.toggleFollow` keeps the newest result in view, and
`test.findInOutput` searches the selected test's output. A test's output, failure message and stack trace are
kept up to 200,000 characters; past that the start and the end are shown, with
a line between them saying how much was left out.

Results are parsed per tool: Maven and Gradle read the JUnit XML reports as they
are written (a Surefire or Failsafe `<reportsDirectory>` of the pom's own, or
of its parent's, is read too), Go uses `go test -json`, npm reads TAP when the
reporter emits it, and Cargo parses libtest output. For `node --test`, Test Results also reads
node:test's own default output, so `"test": "node --test"` fills the tree with no
reporter flag. In TAP output a `describe` block is a group, not a failed test,
and a failure shows its error and stack.

A test file that *Run File* or *Run Test at Caret* runs under its own runner
fills Test Results too, while the Run console shows the runner's usual report:

| Runner | How Test Results reads it |
| --- | --- |
| Jest | `--json --outputFile`, when the run ends |
| Vitest | its `json` reporter beside the default one, when the run ends |
| Deno | `deno test --junit-path`, when the run ends |
| RSpec | `--format json --out` beside the console format your `.rspec` names (else `progress`), when the run ends |
| Minitest, `bin/rails test` | the verbose console (`-v`), test by test |
| PHPUnit | `--log-junit`, when the run ends |
| ExUnit | `mix test --trace`, test by test |
| `dart test`, `flutter test` | `--file-reporter json:`, when the run ends |
| GoogleTest | `--gtest_output=xml:`, when the run ends |
| Catch2 | its XML reporter beside the console one (Catch2 2: the XML reporter only), when the run ends |
| doctest | its XML reporter, when the run ends (the console says little) |

A row opens its test where it failed, else where it is declared. **Rerun
Failed** and **Rerun This Test** narrow the file's run with the runner's own
filter: `-t` for Jest and Vitest, `--filter` for Deno and PHPUnit, `--example`
for RSpec, `-n` for Minitest, `--only test:` for ExUnit, `--name` for Dart,
`--gtest_filter` for GoogleTest, a test spec for Catch2 and `--test-case` for
doctest. A C or C++ test program is built again before them
([C & C++](/docs/c-cpp#tests)).
*Run File* on a Dart test file runs `dart test` (`flutter test` in a
Flutter package). sbt, Mill and Scala CLI tests are not
read yet: their output stays in the Output console. Where a structured format isn't available, the
window says so and points at the Output console.

For an unfiltered JVM run, Editora scans the project's test sources up front and
**pre-seeds the whole expected list greyed-out**, flipping each entry green or
red as results land, so a long run reads like a progress bar rather than classes
appearing already finished. Parameterized and dynamic tests are left out of the
seed, since their case ids are generated at runtime.

![The Test Results tool window after a Maven run: 9 of 9 tests passed with a full green bar and 2.0 s, a filter field, the tree of ShelfTest's methods each ticked with its time, and the run summary on the right: 9 passed, 0 failed, 0 skipped](/screenshots/docs/test-results.png "Test Results after a Maven test run: counts in the header, each test in the tree.")

A test that Surefire re-ran (`rerunFailingTestsCount`) shows its retries: a
test that passed on a retry is marked **flaky ×n**, one that failed every try
**retried ×n**, and the detail pane holds the trace of each try. A filter that
matches nothing, such as a hand-typed `-Dtest=` in *Run custom…*, reads
*No test matched the filter — nothing was run* rather than a failed build.

JUnit test classes and methods also get a **run icon in the gutter** (with a
tooltip naming what it runs), and a test file's right-click menu offers **Run
Tests** for the whole class. `test.runAtCaret` and `test.runClassAtCaret` do the
same from the keyboard (`test.debugClassAtCaret` debugs the class), and `test.rerun`, `test.rerunFailed`, and `test.stop`
control the run. These JUnit gutter icons need a detected Maven or Gradle
project. Kotlin and Groovy test files get them too: a JUnit test in Kotlin can
have a backtick name (``fun `adds a book`()``), a Spock specification's feature
methods (`def "adds a book"()`) are tests, and a Kotest spec (`StringSpec`,
`FunSpec`, `DescribeSpec` and the other spec styles) runs as a whole class (see
[Kotlin tests](/docs/kotlin#tests) and [Groovy tests](/docs/groovy#tests)).
Python test files get their own, one per test (see
[Python tests](#python-tests)). A JavaScript or TypeScript test file has one ▶ for
the whole file, which runs it under Jest, Vitest, Deno or `node --test` (see
[JavaScript and TypeScript tests](/docs/javascript-typescript#tests)); its
results can be rerun one test at a time or failed-only.

**Run Test at Caret** (`test.runAtCaret`) also runs one test in the other test
files Editora debugs at the caret, without the debugger: it runs the file as
*Run File* does, narrowed to the test the caret is in (the whole file when the
caret is in none). That is a Go test (`-test.run`), a Rust `#[test]` (its path,
exactly), a Dart `test` or `group` (`dart test --plain-name`), a `node:test`
test (`--test-name-pattern`, into Test Results), a Deno test, a Jest or Vitest
test, an RSpec example (`rspec file:line`), a Minitest test (`bin/rails test
file:line` in a Rails app, else `-n`), a PHPUnit test (`--filter`), an ExUnit
test (`mix test file:line`) and a C# test (`dotnet test --filter`). Its output
goes where *Run File*'s does: the Run console, and Test Results for every one
of these runners but Go, Rust and C#.

Tests in **nested classes** have their own icons: a method inside a JUnit
`@Nested` class, or inside a static nested test class, gets a ▶, and so does
the nested class itself. Run and Debug address the nested class as
`Outer$Inner`, so only that class's tests run. A class whose tests are all in
nested classes is marked the same way.

**Debug Test at Caret** (`test.debugAtCaret`) and the test-results context menu
launch the selected JUnit method or class through Maven or Gradle with its JVM
suspended, then attach Editora's Java debugger automatically. This needs the
same Java debug adapter as ordinary Java debugging. On Maven, Editora picks a
free loopback port before the launch, passes it in `-Dmaven.surefire.debug`,
and attaches as soon as the forked JVM listens on it, because Surefire 3 prints
the JDWP "Listening for transport" banner only after the test has run. While it
waits, the Test Results header reads *Debug: waiting for the test JVM to open
port N…*, and **Debug: Stop** (`debug.stop`) ends the Maven run before a session exists. After
60 s with no listener the status says so and points at the Output window. A
further fork of the same run (several forks, reruns) is attached after the
first has finished; forks are debugged one at a time. The test JVM prints one
"Debugger failed to attach: handshake failed" line in the Output console: that
is Editora's port check, not an error. Gradle keeps its own banner. In a JavaScript or TypeScript test file,
Debug Test at Caret debugs the test at the caret under its runner (see
[Debugging JavaScript and TypeScript](/docs/javascript-typescript#debugging)). In a Go test file it debugs the
test function at the caret under Delve, and in a Rust `#[test]` function that
test alone under CodeLLDB (see [Debugging Go](/docs/go#debugging) and
[Debugging Rust](/docs/rust#debugging)).

## Testcontainers

JUnit tests that use [Testcontainers](https://testcontainers.com) need nothing
from Editora beyond what any Maven or Gradle test needs: the build tool runs
them, Testcontainers starts their containers, and Test Results, the gutter ▶ and
Run and Debug Test at Caret work as they do for any other test. What they need
is a container engine Testcontainers can reach: Docker, or Podman with its API
socket on (`systemctl --user enable --now podman.socket` on Linux).

The test JVM gets Editora's environment, with your login shell's `PATH` added,
but not the other variables your shell startup files set. Started from a
terminal, Editora passes `DOCKER_HOST` and the other `TESTCONTAINERS_` variables
on. Started from the desktop, it doesn't have them, so a Podman socket set only
in `DOCKER_HOST` isn't found. Put the socket in `~/.testcontainers.properties`
instead, which Testcontainers reads however the JVM was started:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Use your own user id in place of `1000` (`id -u`). Docker Desktop, and Docker's
own socket on Linux, need no setting.

The first run pulls each image, which can take a while. Testcontainers logs the
pull and the container start through SLF4J, so a test-scoped `slf4j-simple`
shows them in the Output console, while Test Results waits for the first
result. Mark the class `@Testcontainers(disabledWithoutDocker = true)` to have
it skipped, rather than failed, on a machine with no engine running.

![Test Results after a Maven run of ShelfTest, whose tests use PostgreSQL in a container: 1 of 7 tests failed, 5 passed, 1 failed and 1 skipped. The failing test is selected, and the detail pane shows its assertion, expected 0.00 but was 0. The editor above has the @Testcontainers class and its PostgreSQLContainer field.](/screenshots/docs/test-results-testcontainers.png "A Testcontainers test class in Test Results: the container starts once, then each test's result fills in.")

`samples/tests/testcontainers/` in the source tree is a Maven project whose tests
run against PostgreSQL this way.

## Python tests

Python tests need no build tool. A test file (`test_*.py` or `*_test.py`) gets
a ▶ on every test pytest would collect: each `test` function, each class named
`Test…` or deriving from `unittest.TestCase`, and each of its `test` methods.
The first line gets one more ▶, **Run the tests in this file**. Run File
(`file.run`) on a test file runs its tests instead of the file. The right-click
menu offers **Run This Test** or **Run Tests**, and **Run Test at Caret**
(`test.runAtCaret`) and **Run Test Class at Caret** (`test.runClassAtCaret`)
work from the keyboard. **Run Tests** (`test.run`) runs every test of the
project when a Python file is in front, or when no build tool is found and the
project root has a `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` or `conftest.py`.

The tests run with the same Python as Run (see
[Python scripts](/docs/python#running)), with the project root and its
`src/` folder on `PYTHONPATH`:

- **With pytest** installed for that Python, Editora runs `python -m pytest`
  from the project root (the file's folder when there is no project) and reads
  its JUnit XML report into Test Results. Failure locations such as
  `tests/test_cart.py:14` are clickable.
- **Without pytest**, tests written with `unittest.TestCase` run with Python's
  own `python -m unittest`, from the test file's folder (a whole-project run
  from the project's `tests` folder, else its root), and the status line says
  so. Their results fill Test Results as they are printed.
- **Otherwise** the status line names the Python and how to install pytest
  there, for example `.venv/bin/python -m pip install pytest`.

The command's output streams to the **Run** console, which starts with the
command line; Stop there or in Test Results stops the tests. **Rerun Failed
Tests** (`test.rerunFailed`) runs only the tests that failed, and
**Rerun This Test**, **Go to Test** and **Rerun Tests** (`test.rerun`) work as
for JUnit; **Rerun Last** in the Run window repeats the test run too.
**Debug This Test** and Debug Test at Caret are described under
[Debugging](/docs/debugging). With the test runner turned off, Python
tests still run, in the Run console only.

Toggle the whole feature under **Settings → Build Tools**
(`view.toggleTestRunner`). It's off in [Simple UI mode](/docs/workspace).

## Code coverage

Editora shows the coverage your own tools measure: it reads the reports they
write, and **Run Tests with Coverage** can have them write one. Each file a report covers
gets a thin stripe in the gutter, before the Git change bars:

- **green**: the tests ran the line;
- **amber**: the line ran, but some of its branches never did;
- **red**: the tests never ran the line.

Hover a stripe to see what it means. The status bar shows the file's share of
covered lines, such as **Coverage 82%**. Its tooltip gives the counts, and
clicking it goes to the next red or amber line
(**Coverage: Go to Next Uncovered Line**, `coverage.nextUncoveredLine`,
wrapping round to the top).

Editora looks for reports in the project's folder, and in each folder right
under it (a Maven module, a Gradle subproject, a package of a monorepo), where
the common tools write them by default:

| Format | Written by | Looked for at |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart and Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), Jest's cobertura reporter | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven and Gradle with JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Go cover profile | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Several reports are put together: a line counts as run if any report says it
ran. A report's relative paths belong to the folder it was written for (the
module or package whose `coverage/` or `target/` holds it): an LCOV path is that
folder's file, and a JaCoCo, Cobertura or Go path matches only files under that
folder. So two packages' `src/index.ts` keep their own coverage. A Go profile
names files by import path, and Editora maps those paths to files using the
module in `go.mod`.

The reports are looked for again when a test run ends, when the window comes
back to the front, when you switch tabs (at most every few seconds), and on
**Coverage: Reload** (`coverage.reload`), which also says what it found. A
report that hasn't changed isn't read again. A project on another computer (over
SSH) is looked in once when you open it; after that only when a test run ends and
on **Coverage: Reload**, since each look there is a round trip per place. One look
reads at most 256 MB of reports, each up to 128 MB. The stripes move with lines you
insert or delete, and stay on those lines when you save. A line you typed after
the report has no stripe. Once you save a file the report is older than, its
stripes fade until the tests run again.

### Run Tests with Coverage

**Run Tests with Coverage** (`test.runWithCoverage`, in **Run → Build**) runs the
project's tests through its build tool with coverage measured, needing no
change to the project. Their results fill Test Results as usual, and the gutter
shows the coverage when the run ends, also when Test Results is off or busy with
another run.

| Build tool | How | Report |
|---|---|---|
| Maven | JaCoCo named in full around `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 or newer) | JaCoCo applied by an init script Editora writes to its config folder, for every project with the Java plugin | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, which Jest takes | `coverage/lcov.info` |

- **Maven with failing tests** still writes the report: the run goes on to
  `jacoco:report` after a failing test. Test Results shows the failures, read
  from Surefire's reports, though Maven itself ends with BUILD SUCCESS.
- **Vitest** writes LCOV only when its configuration asks for it:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Other tools** can't do it without project changes, and the command says so.
  For Cargo, `cargo llvm-cov --lcov --output-path lcov.info` writes a report
  Editora reads.
- **Python:** run pytest with pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle on a remote host** isn't offered, since the init script is on this
  machine.
- **Coverage turned off:** the command asks you to turn it on first.

Turn coverage off under **Settings → Build Tools → Show code coverage**, or with
**Coverage: Toggle Coverage** (`coverage.toggle`). Coverage needs an open
project, and a report saved somewhere else isn't found.
