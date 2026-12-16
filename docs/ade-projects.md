# ADE: the IDE's projects in the sessions sidebar (plan, 2026-12-10)

Status: built (2026-12-10), one PR against `feat/ade`; adl took all four recommended decisions on 2026-12-10 (see
[Decisions](#decisions)). What the build changed from this plan is under [As built](#as-built).

## Problem

The IDE and the ADE do not share a notion of "project". The IDE has a project list; the ADE has chats with folders.

- **The IDE** keeps its projects in `projects.json` (`ProjectManager`). Each `Project(id, name, root)` has a name the
  user can change and one root folder. The index also lists the projects whose windows were open at the last quit
  (`openProjectIds`).
- **The ADE** never reads that list. Its sidebar (`AdeSessionList`, sort `PROJECT`) makes one heading per folder
  that some chat in the catalog (`SessionRecord.projectFolder`) uses, named after the folder. A chat with no folder
  shows under **No project**.

So:

1. A project with no chats is not in the ADE. You cannot start from a project you see. New session asks for a folder
   instead (`AdeNewSessionDialog`, an editable combo of `suggestedFolders()` plus Browse).
2. A project renamed in the IDE keeps its folder name in the ADE.
3. A folder that is not an IDE project gets a heading of its own, looking just like a project.
4. Nothing in the IDE window says a project has ADE sessions.

## Goal

The ADE's sidebar is a tree of the IDE's projects, and every session hangs off one. Starting a session starts it in a
project. The two windows show the same projects under the same names, and a change in one shows in the other.

Non-goals:

- Multi-root projects (`Project` has one root).
- Changing how chats are stored.
- Project-level settings beyond what the worktree choice already remembers.

## Design

### 1. Sidebar: projects, then their sessions

```
SESSIONS                               ⇅  +
NEEDS YOU (2)                              ← across every project (decision 3)
  ! Fix the flaky watcher test   Editora
  ⊗ Bump Gradle                  Torrenta
▾ Editora                         3     +  ← IDE project name, count, New session here
    ◌ Mode picker in the composer
    ✓ Catalog wording
    · Rewind wording
▾ Torrenta                        1     +
    ✓ Bump Gradle
▸ All projects (14)                         ← decision 1
OTHER FOLDERS                              ← decision 2
  ▾ ~/scratch/demo                  Add as project
NO PROJECT
    · Ask about JPMS
```

- **Project headings.** Each heading shows the IDE project's name and the number of unarchived chats. On hover or
  focus it shows a **+** that starts a session in that project. Its context menu has New Session Here, Open in IDE
  and Collapse / Expand. An Other folders heading also has Add as Project (decision 2). Its name is the folder's
  path with the home folder as `~`, and a long one is cut at the front (`…/w11/proj`), so the folder's own name
  stays.
- **Collapsing.** Headings collapse and expand with Left / Right on the heading or a click on the chevron. The state
  is kept per project in `ade-state.json`.
- **Keyboard.** Up / Down still skip expanded headings, as today. A collapsed heading is focusable, because it is
  the only way to reach that project.
- **Order of projects.** The one with the newest chat activity comes first. At equal activity, projects open in an
  IDE window come before the rest.
- **Order of chats.** In a project, pinned chats come first, then the newest, as today.
- **Filter.** The filter matches project names too: a project whose name matches shows all its chats.

### 2. Which project a chat belongs to

A pure function, `AdeProjects.projectOf(record, projects)`, decides:

- **Exact match first:** the project whose `root` equals the record's `projectFolder` after `toRealPath`, falling
  back to `normalize` when the folder is gone.
- **Then a parent:** the project whose root is the longest parent of the folder, for a chat started in a subfolder.
- **Worktree chats** already store their project's folder in `projectFolder`, so they land under their project with
  no extra work.
- **No match** goes under **Other folders** (decision 2). **An empty folder** goes under **No project**.

Nothing new is written to `SessionRecord`: no project id, no migration.

- Renaming a project changes only its heading.
- Moving a project's root on disk leaves its chats under Other folders, as a moved folder behaves today.

The mapping is computed once per catalog or project-list change, never per row or per frame. The catalog already
notifies the list, and `ProjectManager` gets a change listener (section 4).

### 3. New session starts in a project

- **The Project combo.** The dialog's folder combo becomes a Project combo. It lists the IDE's projects by name in
  the sidebar's order, then the other folders the catalog knows, then **Other folder…** (the current Browse). The
  combo shows the name; its tooltip and accessible text say the path.
- **Default choice.** The project of the focused sidebar row (a heading, or a chat in it). Failing that, the project
  of the chat shown, then the ADE window's own project, the IDE's active project (`ProjectManager.active`), the
  project of the session used last, then the first project (`AdeNewSessionDialog.Places.fallback`; UI/UX review
  2026-12-11, V6: an ADE window opened without a project chose the first project of the list).
- **Starting from a heading.** The **+**, the New Session Here row and the New session chord on a heading all open
  the dialog with that project chosen and the focus in First prompt.
- **A folder that isn't a project,** picked with Other folder…, is handled as decision 2 says.
- **Worktree settings.** The worktree switch and base branch stay remembered per folder
  (`AdeWorktreeChoice.remembered`), now shown per project.

### 4. One project list for both windows

- **A change listener.** `ProjectManager` gets `addListener(Runnable)`, fired on the FX thread after an add, a
  remove, a rename, or a reload through `StoreSync` (another process wrote the index). The ADE sidebar, the New
  session dialog and the IDE's project menus listen to it.
- **Adding from the ADE.** Add as Project (decision 2) goes through the same `ProjectManager.add` that the IDE's
  Open Folder uses. The IDE's recent projects, Welcome page and project switcher see the new project at once.
- **Removing a project in the IDE:** see decision 4.

### 5. The IDE side

- **The agent panel.** Its chats list already reads the catalog (decision 7 of [ade-plan.md](ade-plan.md)). Its
  heading gets "N in ADE" for the window's project when the ADE has unarchived chats in it. That text is a link that
  opens the ADE on that project.
- **Window ▸ Open ADE (Ctrl+Alt+A)** opens or raises the ADE with the IDE window's project expanded and its newest
  chat selected. With no chats, the project's heading gets the focus.
- **`editora --ade --project X`** (already exists) selects that project the same way.

### 6. Status grouping

Today the sort icon switches between **By project** and **By status** (decision 8 of [ade-plan.md](ade-plan.md)).
By status existed mainly so a waiting chat is never lost. A **Needs you** group pinned above the projects does that
job, even when the chat's project is collapsed. Decision 3 settles whether By status stays.

## Decisions

adl took the recommendation on all four (2026-12-10). The options are kept for the record.

| # | Question | Options | Taken |
| --- | --- | --- | --- |
| 1 | Which IDE projects show? | (a) All of them. (b) Those with chats or an open IDE window, the rest under a collapsed **All projects (N)** | **(b)**. With dozens of projects, (a) buries the ones in use. All projects is one key away, and the filter searches it |
| 2 | Where do chats in a folder that isn't an IDE project go? | (a) Add the folder to the IDE's projects automatically. (b) An **Other folders** group with Add as Project | **(b)**. The ADE shouldn't change the IDE's project list behind the user's back |
| 3 | What happens to the By status sort? | (a) Drop it and keep a cross-project **Needs you** group on top. (b) Keep it as a second view | **(a)**. One way to read the sidebar; Needs you covers the attention case, and Ready to merge shows as a check badge on the row's pull request icon |
| 4 | What happens to a project's chats when it's removed in the IDE? | (a) Archive them. (b) Keep them, shown under Other folders | **(b)**. Chats hold history, archiving them is one action away, and removing a project from a recent list is often casual |

## Steps

All in one PR against `feat/ade`, with commits in this order:

1. `ProjectManager.addListener`, with tests for add, remove, rename and an external reload.
2. `AdeProjects.projectOf` (pure), with tests for:
   - an exact root, a subfolder and a symlinked root;
   - a missing folder, a worktree record and an empty folder;
   - two projects nested in each other (the longest root wins).
3. The sidebar tree. Rewrite the grouping in `AdeSessionList`; `Group` gains a project id and a kind. It covers:
   - project headings with names, counts and **+**;
   - collapse state in `ade-state.json`;
   - the Needs you, All projects, Other folders and No project groups;
   - the filter on project names.
4. New session's Project combo, its defaults and the heading entry points.
5. Add as Project (decision 2), removal handling (decision 4) and the By status change (decision 3). That includes
   migrating the `adeSidebarSort` setting if By status goes.
6. The IDE side: "N in ADE" in the agent panel, and Open ADE on the window's project.
7. Docs and strings:
   - [ade-sessions.md](ade-sessions.md) (the sidebar) and [ade-ui-design.md](ade-ui-design.md) (layout, states);
   - [ade-plan.md](ade-plan.md): a new row, and an update to decision 8;
   - `user-docs/guide/ade.md` and the CHANGELOG;
   - all 11 catalogs.

## Tests

- **Pure:**
  - `AdeProjectsTest` covers the mapping cases above.
  - `AdeSessionListTest` covers the grouping's order and counts.
- **FX:**
  - A project with no chats shows, if decision 1 allows. Its **+** opens New session with that project chosen.
  - A rename in `ProjectManager` renames the heading without a relaunch.
  - A chat waiting on you shows under Needs you while its project is collapsed.
  - Keyboard: Tab lands on the first chat, Left / Right collapse and expand, and Up / Down reach a collapsed heading.
  - Add as Project makes the IDE's project list grow.
- **Pauta:**
  - Headings have accessible names that include the count and the collapsed state.
  - The accessible-name sweep covers the new controls.
  - Every menu row is tagged with its command.
- **Perf:**
  - The mapping runs once per change.
  - A sidebar with 50 projects and 500 chats rebuilds within the frame budget, checked by a guard-style timing test
    like the existing list tests.
  - The startup A/B is unchanged: the sidebar builds when the ADE opens, never on an IDE-only start.

## As built

- **No reload from another process.** `StoreSync` keeps another process's write to `projects.json` on disk and never
  loads it into this one, so `ProjectManager`'s listener fires on an add, a remove or a rename made in this process
  (any window), not on a reload.
- **Rename.** The IDE has no rename for a project yet; `ProjectManager.rename` is the API the listener and the tests
  use.
- **"Open in an IDE window"** comes from the live IDE windows, read again whenever the ADE window comes to the front,
  an IDE window opens or closes, and on every project-list change.
- **Needs you lifts, it does not copy.** A chat waiting on you lists under Needs you only (naming its project), not
  under its project too; the project's count still includes it.
- **New session's default** falls back to the ADE window's own project before the first project.
- **Other folder…** stays a button beside the Project combo (the old Browse…), not an entry in it: an entry would
  open a folder chooser as the keyboard moved past it.
- **The setting.** `adeSidebarSort` stays in `settings.json`'s shape, so the settings schema is unchanged; any value,
  an old `"status"` too, reads as the project tree.
- **Folds** are kept in `ade-state.json` (schema 3 → 4): `collapsedGroups` and `allProjectsOpen`.
- **Review fixes (#2255 review, P1–P7).**
  - A remote project (`sftp://` root) is left out of the tree and the Project combo (`AdeProjects.local`); a heading's
    folder is the project's `rootPath()`, and a choice is never made from a path this OS cannot parse.
  - A failed chat is in Needs you only while it is unread; once shown it lists under its project with its ⊗.
  - The IDE's "N in ADE" is counted as the heading counts (`AdeProjects.countIn` over the catalog's records not
    archived), off the FX thread, once the catalog is listed.
  - `ProjectManager`'s listeners hear a change once it is saved or its save queued, never before; `WindowManager`
    keeps its remover and lets go in `dispose()`.
  - No `toRealPath` on the FX thread: the sidebar places the chats by the paths as written (`Matcher.plain`) and
    looks up the real paths of the roots and the new folders on a thread of its own (`Matcher.resolve`), placing
    again only if a chat moves.
  - The folds are kept in the order folded, so `ade-state.json`'s cut at 500 keeps the newest.
  - An IDE window opening or closing updates the projects in use at once (`AdeWindows.ideWindowsChanged`).
- **Measured:** the tree for 50 projects and 500 chats rebuilds in about 0.2 ms (median of 41; the guard allows 4 ms,
  a quarter of a frame); placing 500 chats takes about 1.7 ms once per change, each folder resolved once.

## New Project

Added 2026-12-16: the ADE makes projects as well as listing them. Before, a project had to be made in an IDE window
(Project: New Project From Template…, Maven: New Maven Project…, Spring Boot: New Project…), each of which then
opened it in a new IDE window.

- **Entry points.** `ade.newProject` (**Project: New Project…**): File ▸ New Project…, the palette, **New project…**
  on the start screen's project chip, and a row of the first run's recent projects (after Other folder…; the list
  now holds seven projects so the nine digits still reach every row). The Session menu stays at 20 rows.
- **The form** (`AdeNewProject`, an overlay card): Start from (Empty folder, Template…, Maven archetype…, Spring
  Boot…), Name (empty folder only), Location (beside the window's project, else the IDE's active project, else
  home; then the last location used) and Start a Git repository (on). The kind, the location and the Git switch are
  remembered while the app runs, not saved.
- **An empty folder** is made here: refused when it exists with files in it, registered with
  `ProjectManager.createOrGet` and saved queued, as Add as Project does.
- **The other three** are the IDE's own wizards, run over the ADE window by `AdeProjectWizards`: the same
  coordinators (`TemplateCoordinator`, `MavenProjectCoordinator`, `SpringInitializrCoordinator`) with hosts of the
  ADE's own. Their pickers and forms are cards in the ADE overlay, their status lines the echo area, Maven's output
  a small window owned by the ADE window. Where an IDE window opens the new project in a new window, these register
  it and seed its session (`NewMavenProjectSession.register`, `registerSpringBoot`; the template's project is
  registered by its coordinator), so the IDE opens it later on its main class with a run configuration. Templates
  come from an open IDE window's list (it holds the running plugins' templates), else bundled and your own.
- **Git.** `git init --quiet` unless `git rev-parse --show-toplevel` finds a repository already: no repository nested
  in another. The echo line says which happened, or that git failed.
- **Afterwards** the project's heading is selected and the start screen opens on it with the focus in the prompt,
  even when the sidebar folds the project under All projects. No IDE window opens.

Tests: `AdeNewProjectTest` (names, locations, the folder rule, when git runs, the echo line, the Maven and Spring
registration with no window) and `AdeNewProjectFxTest` (the empty project end to end with a real `git init`, a folder
in use refused with the form kept, From Template over the ADE window with no IDE window opened) and
`AdeNewProjectFlowFxTest` (the form's kinds and refusals, a wizard's project and its Git, the wizard hosts: echo
area, overlay, Maven's output window, the Maven and Spring Boot projects handed back).

## Risks

| Risk | Answer |
| --- | --- |
| Many projects make the sidebar long | Decision 1 (b), the kept collapse state, and the filter |
| Path matching misses (symlinks, letter case on macOS and Windows) | `toRealPath`, a case-insensitive compare where the file system is, and tests in the Windows and macOS lanes |
| Two windows write `projects.json` at once | `StoreSync` already handles that, and the listener only reads |
| People lose the status view they rely on | Needs you sits on top, and decision 3 is adl's |
