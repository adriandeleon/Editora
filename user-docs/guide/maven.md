---
title: "Maven"
description: "The Maven tool window: what the tree reads, profiles, modules, every plugin goal, the Build menu and Output console, new Maven projects and updating versions."
category: Run & debug
order: 9
---

Part of [Build tools](/docs/build-tools).

![The Maven tool window beside an open pom.xml: a toolbar, the build root marked Trusted, a search field, the Lifecycle phases from clean to deploy, and the project's profiles](/screenshots/docs/maven.png "The Maven tool window lists the lifecycle phases and the profiles the pom declares.")

## What the tree reads

The tree is built from the nearest `pom.xml` **merged with the `<parent>`
chain found beside it on disk**, followed through `<relativePath>` (Maven's
default `../pom.xml`) while the file is inside the open project and its
coordinates are the ones the child names. In the usual multi-module layout the
profiles, plugins and `<pluginManagement>` are declared once in the parent, so
a module's tree carries its parent's profiles and plugins, a
`pluginManagement` entry gets a goal group titled *(managed)*, and a plugin
version written as `${property}` is resolved through the merged properties, so
the goal list is read from the version the build runs. It is not an
effective pom: nothing is read from a repository, and a parent that is not on
disk under the project contributes nothing.

A bound execution with an id of its own runs as `prefix:goal@id`, so a plugin
bound twice runs the execution you picked, not both. A pom that does not parse
keeps the **Lifecycle** section, so `clean` or `compile` still run, and shows
the parse error under the tree with an **Open pom.xml** link. **Run** in the
mini toolbar is greyed until a task row is selected and while a build runs.
In [Simple UI mode](/docs/workspace-layout#focus-modes) the build tools are off, and
a build command says so.

## Profiles

Each `<profile>` is a **three-state** toggle. The first click turns it on
(`-Pid`); the second turns it off even if Maven would activate it on its own
(`-P!id`); the third leaves it as the pom says. A profile's row notes why Maven
would activate it without `-P`: *active unless another profile is*
(`activeByDefault`), or its `<activation>` condition (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). A profile that your
`~/.m2/settings.xml` lists under `<activeProfiles>` is shown checked and
locked: it is on whatever the command line says. The tree and the
*Show Actions* popup share one set of checked profiles per build root, and
every task of that root carries them.

## Projects below the root

A project whose build files sit one or two folders below the root (a `java/`
subfolder, a repository holding several small builds) lists them in a
**Projects** section at the top of the tree. Picking one makes it the build
root until you switch to a file of another; the current one is marked
*(current)*. Detection never walks above the folder you opened, so a project
opened inside a module never builds the pom above it.

## Every goal a plugin offers

A literal reading of `pom.xml` can show only a goal written inside an explicit
`<execution>`. A plugin declared for **direct invocation**, such as
javafx-maven-plugin, spring-boot-maven-plugin or exec-maven-plugin, carries only
`<configuration>` and no executions, so that reading gives it no row, and
`javafx:run` would be reachable only by typing it into *Run custom…*.

Each plugin therefore gets a **collapsed section listing every goal it offers**,
read from the plugin's own descriptor, with each goal's description (its
Javadoc markup stripped) as its tooltip. Because the goals come from the
descriptor and not from a built-in table of well-known goals, the section
covers whatever plugins are in your pom. The group's tooltip names the version
it read; when the pom pins no version Editora can read, it says the goals are
those of the newest installed version and the build may run another.

The flat *Plugins* section and these per-plugin groups overlap by design and
answer different questions: the flat one is *what this build runs* (with the
phase and execution id in its tooltip), a group is *what this plugin can run*.

It reads your **local repository only, never the network**, so opening a project
never fetches anything and a plugin you have not downloaded contributes
nothing. Results are cached, since detection re-runs on every save and tab
switch. A goal belonging to a plugin declared only inside a profile is not
listed, even when that profile is checked.

## Building a module from its reactor root

In a multi-module project, the Maven tool window of a module starts with a
**Reactor** section holding one toggle, *Build from \<root\> (-pl \<module\> -am)*.
With it on, every task runs from the reactor root as
`mvn -f <root>/pom.xml -pl <module> -am <task>`, so `compile` or `test` in a
module that depends on a sibling builds the sibling too, instead of failing with
"Could not find artifact" until the sibling is installed. The toggle is offered only when the root pom
lists the module and the root is inside the open project; a top-level project
has no Reactor section.

## Run custom… and Rerun Last

**Run custom…** (`maven.runCustom`) takes a free-form goal string. The prompt
starts with the last string you ran, quotes group an argument (`"a b"` is
one), and it says which checked toggles (profiles, the reactor switch) it will
*not* add, so you type them when you want them. Each project keeps a
**history** of the strings it ran, shown as **Recent** rows at the top of the
*Show Actions* popup. **Rerun Last** (`maven.rerunLast`) repeats the last
invocation with the same root, task and toggles, and the status line names
the folder it runs in when that is not the active file's.

## The Build menu and keys

The **Run ▸ Build** submenu holds *Show Actions*, *Run Custom Goal(s)…*,
*Rerun Last*, *Stop* and *Refresh pom.xml*, then the Maven and Output tool
windows, so they can be reached from the menu as well as from the stripe and the
palette.
**Rerun Last** has no default key in any keymap. The IntelliJ keymap binds the
Output window to `Alt+Shift+B` (`⌥⇧B`), as IntelliJ IDEA does; the other
keymaps bind nothing by default, and any `maven.*` command can be bound
in [Keymaps](/docs/keymaps).

## The Output console

The Maven tab of the Output console colours `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` and `BUILD FAILURE` lines under every editor theme (and, in any tab, a
log line's timestamp, level, thread, logger, exceptions and stack frames), and a compiler
location such as `App.java:[5,18]` is a link that opens the file at that line
and column, as stack-trace lines already were. Its header has four controls
beside Stop and Clear:

- **Find** (the magnifier, or the editor's Find chord while the console has
  focus) opens a find bar over the output. Every match is highlighted while the
  bar is open, the current one more strongly, and output that arrives meanwhile
  is highlighted and counted too.
- **Filter** (the funnel, or *Output: Filter*, `buildOutput.filter`) shows only
  the lines of a level and above, or that match a pattern, as the
  [log viewer](/docs/log-viewer) filters a log. A stack trace stays with its
  ERROR line, and new output is filtered as it arrives.
- **Previous run** keeps the run before this one behind a toggle, so a failure
  can be compared with the build before it without re-running; Clear drops it.
  The header's buttons are commands too: *Output: Clear Output*
  (`buildOutput.clear`), *Output: Show Previous Run* (`buildOutput.previousRun`)
  and *Output: Stop Output's Job* (`buildOutput.stop`).
- **Save output…** writes the console to a file (`maven-output.txt` is
  suggested).
- **Stop** ends the build, and the console header, the status bar and Test
  Results then read **Stopped**, not an exit code or "Run failed".

Starting a task while another runs asks **Stop and run**: the new task starts
once the stopped build has exited. The console keeps the newest 200,000
characters and says at the top when it dropped older output.

## The Maven submenu

A **Maven** submenu appears wherever there's a pom in hand: on a `pom.xml` in the
editor's right-click menu, and on a folder or a `pom.xml` row in the Project
tree. It carries **Update Versions**, **Show Actions** and **Run custom…**, and
each acts on the pom it was opened on: right-click `moduleB/pom.xml` (or its
folder) and they read, list and run that module, not the one the active editor
tab is in. When that folder is not the active tab's, the status line names it.
*Rerun Last* and *Stop* are window-wide, so they are not in the submenu; the
palette and the tool window keep them. Inside the submenu the entries drop
their "Maven:" prefix, since the submenu already says it.

One builder serves all three surfaces, so they always offer the same actions.
It offers nothing when Maven is off, when there's no pom above the folder, or on
a file that isn't itself a `pom.xml`.

## New Maven Project

**Maven: New Maven Project…** (`maven.newProject`) creates a project from an
archetype and opens it in its own window. It is in the File menu (**New Project ▸
New Maven Project…**), in the Project tree's **New ▸** submenu on a folder, and in the palette, where
**Maven: New Maven Project in Folder…** (`maven.newProjectHere`) asks for the parent
folder first. It runs your own Maven (the command override, else `mvn` on your
`PATH`), never a wrapper found in the target folder, and says so before the
wizard opens when there is none. That Maven runs on the **Default JDK** chosen
under Build Tools, and while it generates the Output window opens on a **New
Project** tab and a background task shows in the status bar.

The archetype picker starts with a **curated list of eight** that generate and
build on a current JDK: Apache's `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` and `-plugin` (1.5), OpenJFX's `javafx-archetype-simple` and
`javafx-archetype-fxml`, and Apache Camel's `camel-archetype-java`. Below them,
**Custom archetype…** takes a `groupId:artifactId:version`, and **Load full
catalog…** fetches Maven Central's catalog. That file is about 18 MB and lists
every published version of every archetype; Editora streams it into one row per
archetype at its newest version (about 3,800 rows) and caches the result under
`~/.editora/cache/archetype-catalog.json` for a day, after which the next load
asks Central whether the file changed before downloading it again. A fetch that
fails falls back to the cached rows, or to the curated list, with the error
shown. Every row reads `groupId:artifactId:version — description`, typing
filters on both, and where the catalog lists a curated archetype the curated
pin wins. A curated archetype runs at once; one you typed or loaded is
third-party code, so the wizard asks before Maven downloads and runs it. The
question names the archetype's repository; **Generate** allows it once,
**Trust and Generate** also skips the question for that archetype until
Editora is closed, and **Cancel** returns to the form with your fields kept.
**Maven: Set Archetype Catalog URL…** (`maven.setArchetypeCatalogUrl`) points
*Load full catalog…* elsewhere (`https` only).

The form then takes the name, location and coordinates. The package is
derived from the group and artifact ids in lower case, the way IntelliJ does it
(`my-app` becomes `my_app`). The status line under the form says which field
still blocks **Create**, and once the form is complete it says *Will create
\<folder\>*, with a relative or `~` location resolved to the folder it means.
The folder may exist if it is empty; a folder with files in it is refused. A
collapsed **Advanced** section takes the project `<url>`, the Java release
(for the quickstart archetype it is passed as the archetype's own
`javaCompilerVersion`) and the **Update dependencies and plugins to the latest
versions** option described below. Once the archetype is in your local
repository, an **Archetype properties** section lists the properties the
archetype declares (a JavaFX or JUnit version, say) with their defaults; a
value you leave empty keeps what the archetype writes.

The generated `pom.xml` opens in the new project's window, and the project
gets a run configuration for its main class whose
[before-launch step](/docs/run-debug#a-step-before-the-launch) is
`maven:compile` and whose working directory is blank (the project root), so
the first Run builds before it launches. A JavaFX archetype gets no run
configuration, because its main class cannot be launched as a plain classpath
program; the status line says to run it with `javafx:run`. A project generated
inside an open aggregator is added to that aggregator's `<modules>` and stays a
module of it, rather than opening as a second project.

## Update the versions in an existing project

**`maven.updateVersions`** checks the nearest `pom.xml`'s dependencies and
plugins against Maven Central and **shows what would change before writing
anything**. The lookups run in parallel under a background task; they stop at
the first connection failure (*Maven Central could not be reached*), and
running the command again while a check is in flight cancels the first. The
dialog lists a **checkbox per row**, current → latest, grouped under
**Dependencies**, **BOM imports**, **Plugins**, **Parent** and **Properties**;
a jump of the leading number (JUnit 5 → 6) carries a **major** tag, and a BOM
import has its own group because its bump re-versions everything it manages.
Untick the rows you do not want, or decline the whole dialog. Nothing is
written until you accept.

The update is applied **through the open buffer as a single edit**, so one
`C-z` takes the whole thing back and the buffer is left dirty for you to save.
Only a pom that isn't open is written to disk.

It has three limits:

- Maven Central's `<release>` marker is **not trusted**. It means "newest
  non-snapshot published", which for `maven-surefire-plugin` was a milestone for
  years; the full version list is filtered for stability instead.
- A version is **never walked backwards**, which an unguarded set-to-latest
  would do to a pom pinned on purpose. Versions are ordered by Maven's own
  rules (a port of its `ComparableVersion`), not as semver, so a number beats a
  qualifier and `guava 33.0.0-jre` is never "updated" to `r09`; a candidate whose
  leading number is below the current one is never offered either.
- A **property-driven version** (`${junit.version}`) is never rewritten in
  place, and neither is a range (`[2.0,3.0)`) or `LATEST` / `RELEASE`. When the
  property is declared in this pom and referenced **only from `<version>`
  elements**, the dialog offers the property itself under **Properties**, so
  the modern way of pinning is covered. A property also used elsewhere (a
  plugin configuration, a resource filter) is left alone, and so is a name the
  pom's own `<properties>` do not declare, such as `${project.version}`.

The dialog's footer counts what was not checked and why: *3 versions were not
checked: 2 property-driven, 1 inherited*. A dependency or plugin with no
`<version>` of its own is *inherited*: its version comes from a parent or a
BOM, and writing one would change how it is resolved. In a module, the dialog
offers the **parent's version** as a row and a **Check the Parent pom.xml**
button that runs the same check on the parent found through `<relativePath>`.
A pom that pins nothing of its own says so with the same two counts. Each
artifact is resolved independently, so one coordinate missing from Central
leaves that version alone rather than failing the rest.

The same option is offered up front when
[generating a new project](#new-maven-project): the wizard's **Update
dependencies and plugins to the latest versions** resolves both through this
same Maven Central path and stability filter, so a brand-new project never
starts on a milestone or beta, and the status reports both counts (*Versions
updated: 3 dependencies, 2 plugins*).
