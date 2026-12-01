---
title: Build tools
description: Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, the Clojure CLI, Leiningen and Babashka each get an IntelliJ-style tasks tool window that streams to a shared Output console.
category: Run & debug
order: 8
---

Each detected build tool gets its own **tasks tool window** (its stripe appears
when the tool's marker file is present, docked on the right by default): a
browsable tree of the tool's goals, scripts, or targets with a mini toolbar
(Run / Reload / Stop / Run custom…).
Double-click or Enter runs a task, and the output streams to the shared **Output**
window, which has **one tab per tool** (created on first run and
selected while it runs), so two builds running at once stay in separate tabs
instead of interleaving. A searchable actions popup is also available from the
palette (`<tool>.showActions`, e.g. *Maven: Show Actions*). `tool.<tool>` opens
the tasks window; `tool.buildOutput` opens the Output console. It's **on by
default**, and each tool is inert until its marker file is found.

The console holds more than build output. Alongside a tab per build tool it
carries a **CI** tab for a [failed GitHub Actions log](/docs/github), and a
**Git** and **GitHub** tab holding a transcript of the `git` / `gh` commands
Editora ran on your behalf, each with its output, exit code and duration.

While a build runs, a spinner turns beside its status and in its tab's title,
so a build in a tab you are not looking at still shows it is running; a **Git**
tab spins while a clone streams. In **Test Results** the spinner also covers
the compile step before the first test reports.

| Tool | Marker | Actions |
| --- | --- | --- |
| Maven | `pom.xml` | Lifecycle phases, profiles (three-state: off, `-P`, `-P!id`, with the condition that activates each), each plugin's bound goals and its full goal list, a *Reactor* toggle in a module, a *Projects* section when the build files sit below the root, and *Run custom…* |
| npm (the **Package Scripts** window) | `package.json` | One entry per `scripts` name, plus `install` / `ci` |
| Cargo | `Cargo.toml` | Standard subcommands, `[[bin]]` / `[[example]]` targets, and a `--release` toggle |
| Go | `go.mod` / `go.work` | Standard subcommands over the whole module |
| Gradle | `build.gradle[.kts]` | Common tasks, plus *Load all tasks…* |
| sbt | `build.sbt` | Common tasks (`compile`, `test`, `run`, `clean`, `package`, …), plus *Load all tasks…*: each subproject's `compile`, `test` and `run` |
| Mill | `build.mill` (or a Mill 0.x `build.sc`) | `__.compile`, `__.test`, `clean` and `resolve _`, plus *Load all tasks…*: each module's `compile` and `run`, and each test module |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` and `clean` over the project folder |
| Clojure CLI | `deps.edn` | The aliases that run something (`-M:test`, `-X:build`, `-T:build`), plus prepare (`-P`), `deps tree`, `deps list` and the classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Each task in `:tasks` (`bb run <task>`), plus `bb tasks` |

Maven, Gradle and Mill prefer the project's own `./mvnw` / `./gradlew` /
`./mill` launcher, falling back to `mvn` / `gradle` / `mill` on your `PATH`. sbt
runs `sbt` and Scala CLI `scala-cli` from your `PATH`; sbt runs each task as one
batch command (`sbt compile`), which with sbt 2 starts sbt's server in the
background and keeps it for the next task. *Load all tasks…* runs the tool once
to list the build (`sbt projects`, `mill resolve __.compile`), which takes a
while the first time. A `package.json` project uses its own package manager
(npm, pnpm, yarn or bun); see
[npm and other package managers](#npm-and-other-package-managers).

A build runs code the repository supplies, with your privileges, beyond the
task you pick: a shipped `./mvnw`, `./gradlew` or `./mill`, the pom's plugins
and the files under `.mvn/`, every Gradle build script, sbt's `build.sbt` and
`project/` and Mill's `build.mill` (Scala the build compiles and runs),
Leiningen's `project.clj` and its plugins, a Babashka task's `:init` and
`:depends`, the JVM options a `deps.edn` alias adds (such as a `-javaagent`),
Cargo's `build.rs` scripts and procedural macros, the macros and compiler
plugins a Scala CLI compile runs, and npm's `pre` and `post` scripts, install
hooks and a yarn the repository ships through `.yarnrc.yml`'s `yarnPath`. So
the **first build of any kind** in a folder you have not trusted asks once,
whether it would run the repository's launcher or your own `mvn`, `sbt`,
`mill`, `lein`, `cargo` or `npm`. The **Workspace Trust** prompt lists what it
found: the launcher script, the pom's plugin coordinates (the first eight, then
"and *n* more"), the `.mvn/` files, the Gradle build scripts, the sbt and Mill
build files with a `mill-build/` meta-build, the launcher options files
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), the Cargo and
package manager settings (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), and a project
`.editora/settings.json` that replaces the build command, with the command it
sets. Trust is remembered
for the folder that ships the wrapper, else the open project, and for the
folders inside it; a module never silently covers a script one level up. The
tasks window's header shows **Trusted** or **Not trusted yet** with a
**Revoke** button. The same question fronts *Load all tasks…*, Test Results,
the build before Run and Debug, Run and Debug on a file of a Leiningen,
`deps.edn`, `bb.edn` or Scala CLI project or of an sbt or Mill build, an npm
[run configuration](/docs/run-debug#what-a-configuration-can-launch), and
Maven's classpath fallback. Declining cancels the run; nothing quieter runs
instead. Review or revoke trust under
[Trusted folders](/docs/trusted-folders). Only Go builds are not
asked about: `go build` never runs a module's code, and `go run` and `go test`
run it because that is the task you picked.

Choose the JDK used for Maven under **Settings → Build Tools → Default JDK**.
The selector finds installed JDKs in standard platform locations and through SDKMAN, asdf, mise, Jabba, and JetBrains-managed installs;
**System default** keeps using `JAVA_HOME` / `PATH`. The choice supplies both
`JAVA_HOME` and the matching `java` executable to Maven tasks, Maven classpath
resolution, Java Run and Debug, and before-launch commands, and the same JDK
runs sbt, Mill, Scala CLI and Scala's Run and Debug, the
[New Maven Project](/docs/maven#new-maven-project) wizard's Maven, and the
[Maven `pom.xml` server](/docs/xml#pomxml-and-the-maven-server).
A Java file without a build tool (a loose file, or a project folder with no
`pom.xml` or Gradle build) runs and debugs on it too, and it is the default JDK
of the [Java language server](/docs/java#language-server): the
JDK it builds those files for, shows JDK sources from, and runs Gradle imports
on. With **System default**, they use the `java` on your `PATH`. A changed
Default JDK reaches a running language server at once, with no restart.
A saved run configuration can override it for one project or launch. With
**System default** and no `JAVA_HOME`, the program a Maven Run launches uses the
`java` on your `PATH`, which may not be the version Maven compiled with.
A Java run configuration's before-launch command runs in the project root,
whatever the configuration's working directory, so a `mvn compile` or
`gradle classes` step finds the build file.

## The project's JDK, Maven, Gradle, sbt and GraalVM

A project can name its own JDK, Maven, Gradle, sbt and GraalVM, so everyone who
opens it builds with the same versions. Editora reads them, in this order for
each tool:

1. **Editora's project settings** (`toolchain` in `.editora/settings.json`),
   applied only in a [trusted folder](/docs/trusted-folders).
2. **The project's files**, the way [jkit](https://jkit-project.dev/) reads
   them: `jkit.toml` (or `.jkit.toml`), or else `.sdkmanrc`, `.tool-versions`
   (asdf, mise) and `.java-version` together. When jkit is installed, Editora
   asks jkit itself (`jkit status`), so the editor, your shells and CI agree;
   without jkit, Editora reads the `.sdkmanrc`.
3. Your own choice in Settings (the **Default JDK** above), else `PATH`.

The JDK found this way runs Java Run and Debug, Maven and Gradle builds and the
Java language server; the Maven, Gradle or sbt runs that project's builds when it
has no wrapper. The versions are matched among what jkit and SDKMAN installed
and every other JDK on the machine. When the project names one that is not
installed, the status line says so once; **Java Toolchain: Install the Project's
Tools** (`toolchain.installProjectTools`) installs it with `jkit sync`.

**Java Toolchain: Set Project JDK…** (and Maven, Gradle, sbt, GraalVM) picks an
install and asks where to keep the choice: `jkit.toml` (written by `jkit pin`,
read by jkit everywhere), `.sdkmanrc`, or Editora's project settings. A new
`jkit.toml` takes over from the folder's `.sdkmanrc`, `.tool-versions` and
`.java-version` for jkit, so the pins they made are copied into it first.
Choosing **My own (Settings)** removes the project's choice from all three.

### jkit

[jkit](https://jkit-project.dev/) installs and switches JDKs, Maven, Gradle and
sbt. Editora drives it through its `--json` output: every jkit command is in the
Command Palette under **Java Toolchain**, and in **Tools ▸ Java Toolchain**.
They are lit in the No Project window and in a project where Maven, Gradle,
sbt, Mill, Scala CLI or a Clojure build was found; in any other project they
are grayed.

| Command | jkit |
| --- | --- |
| Install a JDK / GraalVM / Maven / Gradle / sbt with jkit… | `jkit search`, `jkit install` |
| Sync the Project with jkit | `jkit sync` (a dry run first; builds jkit cannot verify only if you say so) |
| Show jkit Status | `jkit status`: each tool's pin, what it picks, and jkit's hints |
| Upgrade jkit's Installs | `jkit upgrade` (newest build of each installed version) |
| Show jkit Installs… / Set jkit's Default… / Remove a jkit Install… | `jkit list`, `jkit use --global`, `jkit remove` |
| Remove Older jkit Builds… | `jkit prune` |
| jkit Settings… / Set jkit's Default JDK or GraalVM Vendor… / Toggle jkit Switching on cd | `jkit config` |
| Check jkit Setup (and Network) | `jkit doctor` |
| Add jkit to My Shell… | `jkit hook --install` |
| Update jkit | `jkit self-update` |

**Settings → Build Tools → jkit** sets the jkit program (blank finds `jkit` on
`PATH`), shows whether it was found, and links to **jkit Settings…** and
**Check Setup**. jkit's own settings (the default vendors, switching on `cd`)
live in jkit's `~/.jkit/config.toml`; a value set by an environment variable
wins there and is shown but cannot be changed. [Doctor](/docs/doctor)'s
Build Tools section has a jkit row with the first problem `jkit doctor` finds.
Editora needs jkit 0.4.0 or newer for its settings and **Update jkit**; an older
jkit says so.

In a [remote project](/docs/remote#allowing-a-host-to-run-commands), Maven,
Gradle, npm, Cargo and Go builds and test runs start on the host, over the same
SSH connection, with output and Stop as for a local build (the Output console
takes no input: a build is not interactive). The wrappers are looked for on the
host, and Java is the host's own (or the **JDK home** set for that host in
Settings → Remote), never the local Default JDK. A **Maven** command can be set
per host there too, beside the JDK home, for a host whose `PATH` finds the
wrong `mvn` or none.

A project whose tools [run in a container](/docs/remote#tools-in-a-container)
or, on Windows, [in a WSL distribution](/docs/remote#tools-in-wsl-windows) runs
its builds and test runs there the same way, with the wrappers, Java and
environment found inside. The wrapper run there is the POSIX `./mvnw` or
`./gradlew`, also when Editora itself runs on Windows.

Discovery parses the marker file directly, with no shell-out and no new
dependency, so it's instant and offline. Toggle each under **Settings → Build
Tools**.

Each tool's card there has a **Command override** field with **Browse…** and a
**Detected** line for the program a run uses when the project has no wrapper:
the override, or else the tool's own command. For example *mvn: found
(/usr/bin/mvn)* or *gradle: not found*. A misspelled override is still saved;
the line shows that it is not found. Below it, **Project** says whether the
active file's project uses the tool and, for Maven and Gradle, which program a
build of it really runs: *./mvnw (trusted)*, *./mvnw (not trusted yet)*, *mvn
on PATH*, or the override. [Doctor](/docs/doctor)'s Build Tools
section says the same. The command row is greyed while that tool is turned off.

The same page has **Build before Run and Debug** (on): in a Maven or Gradle
project, Run, **Debug: Debug Main Class…** and Debug on a run configuration first
compile with the build tool (`compile` or `compileJava`, or the test variant for
a class under `src/test`), as described under
[Running a project's main class](/docs/run-debug#running-a-projects-main-class).
A run configuration with its own before-launch step runs that step instead.
Turn it off and Run launches whatever `target/classes` holds, while Debug builds
with the Java language server.

Debug on a file (**Debug: Start / Continue** in a Java file, or the gutter's
Debug ▶) always builds with the Java language server, and stops on compile
errors. In a
Gradle project the language server writes its classes to `bin/` in the project
folder, so add `bin/` to your `.gitignore`. The Gradle daemons it starts for
its imports stop after 10 idle minutes.

## Clojure

A `deps.edn` gets a **Clojure CLI** tasks window. An alias with `:main-opts` is
listed as `-M:<alias>`, one with `:exec-fn` as `-X:<alias>`, and one with only
`:ns-default` as the tool `-T:<alias>`; an alias that only adds dependencies or
paths runs nothing on its own and is not listed. The CLI's own commands follow:
download the dependencies (`clojure -P`), print the dependency tree and list,
and print the classpath.

A `project.clj` gets a **Leiningen** window with the common `lein` tasks. A
`project.clj` is Clojure code, so its aliases and its plugins' tasks are not
read; run them with *Run custom…*.

A `bb.edn` gets a **Babashka** window with one entry per task in its `:tasks`,
in file order, run as `bb run <task>`. Private tasks (a name starting with `-`)
are left out, as `bb tasks` leaves them out.

The three tools run `clojure`, `lein` and `bb` from your `PATH`, or the command
override in their Settings cards. Their test tasks stream to the Output console;
the Test Results window does not read Clojure test runners' output. Running and
debugging a single Clojure file is covered in
[Clojure files](/docs/clojure#running).

## npm and other package managers

The `package.json` scripts are in the **Package Scripts** tool window
(`tool.npm`). Each row shows a script's name; hover it to see the command it
runs. Run one with double-click or Enter. Scripts run as
`<manager> run <name>`, where the manager is the one the project uses:

1. the `packageManager` field of `package.json` (for example `"pnpm@9.12.0"`);
2. else the lockfile: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, a `bun`
   lockfile → bun;
3. else npm.

In a **workspace** (a monorepo), a member package has no lockfile of its own, so
Editora looks upward to the workspace root that has the `packageManager` field,
the lockfile or a `pnpm-workspace.yaml`, and stops at the project root. A member
of a pnpm workspace therefore runs pnpm, not npm, and is never offered
`npm install`. `install` from a member runs in the member's folder; pnpm, yarn
and npm 7 or newer find the workspace root themselves. Run configurations of
the npm type use the same manager.

Its commands are **Package Scripts: Show Actions** (`npm.showActions`),
**Package Scripts: Run Custom Task(s)…** (`npm.runCustom`), **Package Scripts:
Stop** (`npm.stop`), **Package Scripts: Rerun Last** (`npm.rerunLast`) and
**Package Scripts: Refresh package.json** (`npm.refresh`). **View: Toggle
Package Scripts** (`view.toggleNpmSupport`) turns the window, its actions popup
and its Output tab on or off.

The **Node.js** card in **Settings → Build Tools**, just
above the npm card, has the **Node.js** field: the Node.js for Run, npm scripts,
Debug, the language servers and HTTP scripts. Left blank, Editora uses `node`
on your `PATH`. A project's `.nvmrc` or `.node-version` wins over the field
when nvm has that version (see
[Which Node.js runs](/docs/javascript-typescript#running)). The card can be edited
while JavaScript debugging is turned off.

The npm card on the same page names the manager
the active project uses and why, for example *pnpm (pnpm-lock.yaml)*. Its
**Command override** applies only when it names that same manager, or is a
wrapper script of your own; an override of `npm` does not make a pnpm or yarn
project run npm.

The window always shows the project's own `package.json`: opening a file inside
`node_modules` does not switch it to that dependency's scripts.

![package.json open beside the Package Scripts tool window: Build root npm, a filter field, the Scripts section with start, build, test and lint, and a Common section with install and ci](/screenshots/docs/package-scripts.png "Package Scripts lists the scripts of the project's package.json, plus install and ci; double-click runs one.")

**When something is missing,** the Output console says how to fix it instead of
showing an error from Java:

- a missing npm says to install Node.js (npm comes with it);
- a missing pnpm or yarn says which file asked for it, and to run
  `corepack enable` (corepack comes with Node.js) or install it;
- a missing bun says to install it from bun.sh;
- a script that fails while the package has no `node_modules` suggests running
  `<manager> install` first;
- a `package.json` that can't be read says where the mistake is.

Runs stream to the **Package Scripts** tab of the Output window, which shows
the colours the script prints and the Node.js it runs under, such as
**Node.js 24.18.1**. The tab, and the Run console of an npm script
configuration, start with the command line that runs, and the status bar names
the manager that ran, for example *pnpm finished successfully*.

Scripts use the same Node.js as [Run](/docs/javascript-typescript#running): that
Node.js's folder goes first on the script's `PATH`, and the npm beside it runs.
So the `node` that a script's own commands call is the same Node.js too. Stop
first sends Ctrl+C (SIGINT), so the script and its child processes can clean
up.

## More on builds

- [Maven](/docs/maven): the Maven tool window: what the tree reads, profiles, modules, every plugin goal, the Build menu and Output console, new Maven projects and updating versions.
- [Test runner](/docs/test-runner): run and debug tests from the gutter or the Test Results window, with live results, rerunning failures, and Java, Python, JavaScript, Go, Rust and other frameworks.
