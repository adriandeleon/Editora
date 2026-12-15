---
title: Activity
description: "The Activity tab: what Editora is running and what it costs — its own memory and CPU, the programs it started, background work, and plugin time — and how to stop, restart or cancel them."
category: Help
order: 4
---

**`View: Activity`** (in the Tools menu, next to Doctor, and in the command
palette) opens a tab that shows what Editora is running right now and what each
part costs. Clicking the busy indicator in the status bar opens it too.

Use it when Editora feels slow, the fans spin up, or a language server seems
stuck: it tells you whether the cost is Editora itself, a language server
re-indexing, a build, a terminal program, or a plugin. [Doctor](/docs/doctor)
answers a different question — whether your tools are installed and set up.

The tab updates every 2 seconds while it is the tab you are looking at. When it
is closed, behind another tab, or its window is minimised, it measures nothing.

![The Activity tab: cards for CPU, Memory, Heap, UI thread delay, garbage collection, threads and buffers at the top, the first three over a line of their last two minutes; Stop, Restart, Cancel Task and Copy Report buttons; the list shows Programs Editora started with Editora itself and a terminal's bash, expanded to the sleep 600 it runs, each with its icon, PID, CPU, memory and time, with a bar under CPU and Memory; the Terminal panel below runs sleep 600](/screenshots/docs/activity.png "Activity with a terminal open: bash counts the sleep it started, and expands to show it.")

## The figures at the top

Each figure is a card. **CPU**, **Memory** and **UI thread delay** draw their
last two minutes beside the number, so a climb or a spike shows at a glance;
**Heap** shows a bar of how full it is.

- **CPU** — how busy Editora is, as a percentage of one core (200 % means two
  cores' worth).
- **Memory** — all the memory the Editora process holds (the heap, plus the
  Java runtime, the graphics pipeline and native libraries).
- **Heap** — memory Editora's Java code is using, of the most it may use.
- **UI thread delay** — how late the user interface answers, with the worst
  delay of the last 10 seconds under it. A few milliseconds is normal; a delay
  you can feel shows up here as hundreds. **Copy Report** also gives the
  longest one since the tab opened.
- **Garbage collection** — time spent freeing memory in the last minute.
  Seconds here usually mean the heap is nearly full.
- **Threads** and **Buffers** — the number of threads, and memory outside the
  heap (the search index is read from disk this way).

A card turns amber when its figure is worth a look and red when it is a
problem: a UI thread delay of 100 ms (red at half a second) in the last 10
seconds, a heap 85 % full (red at 95 %), or a second of garbage collection in
the last minute (red at five).

## Your attention this week

Once you have used the ADE, a row of cards under the figures counts how much
of your attention its sessions took this week, with last week's number under
each:

- **Asked you** — how many times a session stopped to ask you something: a
  permission, a question or a plan to approve.
- **Waited on you** — how long sessions waited for those answers, added up.
- **Turns stopped** and **Rewinds** — the turns you stopped while they ran,
  and the times you rewound a session to an earlier prompt.
- **Not verified** — turns that changed code and ran no check after it.
- **Looked stuck** — turns that went round in circles.

Fewer is better: the same work asking less of you. The counts are kept on this
computer only, one small file a week in the `attention` folder of Editora's
settings folder, and nothing is sent anywhere. Files older than 26 weeks are
removed.

## The list

**Programs Editora started** lists Editora itself and each program it runs: language
servers, debug adapters, terminal shells, Run configurations, builds, agents
and file watchers. Each row shows what kind of program it is and its project
folder, with CPU, memory and how long it has run. An icon says what kind of
program each row is, and a bar under CPU and Memory shows which rows cost the
most. A row counts the programs it
started in turn (jdtls, for example, is a script that starts Java); expand it to
see them.

**Not tracked by Editora** appears only when Editora has a child process it did not
start through its process registry. Those are not stopped when Editora quits.
If one stays listed, please report it with **Copy Report**.

**On other machines** lists programs running over SSH, in a container or in WSL.
They have no CPU or memory figures.

**Background work** lists what every window is doing in the background — a
search, an install, a Gradle task list — with how long it has been running.

**Plugins** lists each running plugin with the number of its calls Editora has
timed, the slowest one, the total time, and any failures. Plugins share
Editora's memory, so only their time can be shown, not their memory. Timing
starts when you first open the tab.

## Acting on a row

Select a row, then use the buttons above the list, its right-click menu, or the
command palette:

| Action | Command | Works on |
| --- | --- | --- |
| **Stop** | `activity.stopSelected` | A program Editora started, with the programs it started. Terminals, runs, builds and agents ask first, because stopping them can lose work. |
| **Restart** | `activity.restartSelected` | A language server. |
| **Cancel Task** | `activity.cancelSelected` | Background work that can be cancelled. |
| **Copy Command Line** | `activity.copyCommandLine` | Any process. |
| **Copy Report** | `activity.copyReport` | The whole tab, as text for a bug report. |

![The Stop question over the Activity tab, with bash selected: Stop "bash" and the programs it started? Anything it has not saved is lost. Cancel and a red Stop button](/screenshots/docs/activity-stop.png "Stop on a terminal asks first; Cancel leaves it running.")
