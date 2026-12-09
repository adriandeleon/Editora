# ADE: language-server cost per worktree (measured 2026-12-08)

The ADE profile gives each agent session on a Git project its own worktree, and milestone M2 makes project
services per folder, so every worktree can get its own language servers. The plan promises lazy start, idle
shutdown and a cap on concurrent heavy servers. This page supplies the numbers behind those three: what one, three
and five servers cost, what a restart after idle shutdown costs, and what can be shared between worktrees of one
repository.

Nothing was built. The servers were started the way Editora starts them, by a small LSP client outside Editora.

## Results in short

- **jdtls is the only heavy server.** On the Editora repository (5,940 Java files) one cold jdtls peaks at
  **1.9 GB**, settles at **1.0–1.3 GB**, burns **~150 CPU-seconds** (2.2 cores on average, 4–5 at peak) and
  takes **~67 s** until its index is ready. The first diagnostics on an open file arrive in **5–8 s**.
- **Concurrent cold starts get expensive fast.** Five at once peaked at **9.2 GB** in total and used all 12
  cores the test allowed. First diagnostics took **25–44 s** instead of 5 s, and indexing took **148–207 s**
  instead of 67 s.
- **A restart after idle shutdown is cheap** when the `-data` workspace is kept: first diagnostics in **3.1 s**,
  index ready in **4.2 s**, 9–14 CPU-seconds. The restarted JVM also uses less memory (0.3–0.85 GB) than the one
  it replaced (1.0–1.3 GB).
- **An index cannot be shared between worktrees.** A copy of a warmed workspace given to another worktree
  re-indexed from scratch, in the same time as a cold start. jdtls's **shared library index**
  (`-Djdt.core.sharedIndexLocation`) cuts disk per worktree from **153 MB to 18 MB**, but saves only about 10% of
  the indexing time. Two and three jdtls filling it at once did so safely, and Editora now turns it on
  ([measured 2026-12-09](#shared-library-index-under-concurrency-measured-2026-12-09)). The Maven local repository (`~/.m2`) is already shared and adds nothing per worktree.
- **TypeScript and Python are light.** On the samples, typescript-language-server used ~565 MB (one ~1.1 GB on a
  medium Astro site) and pyright ~160–180 MB. Both produced diagnostics in under 1.3 s, even five at once.
- **Recommendation:** count only jdtls against the cap. Allow **1 / 2 / 4 / 6** live heavy servers at
  **8 / 16 / 32 / 64+ GB** of RAM. Cold-index **at most one** jdtls at a time below 32 GB, and **two** at 32 GB
  and above. Keep the 3-minute idle grace, and when the cap is reached, evict the least recently used idle server
  at once. Details are in [Recommendations](#recommendations).

## Setup

| | |
| --- | --- |
| Machine | i7-13700K (24 threads), 125 GB RAM, Debian 13. The machine is shared: other sessions were running Maven (load average 2–15) |
| Limits | every server was started under `taskset -c 0-11 nice -n 10`, so the CPU ceiling is **12 threads** |
| jdtls | 1.63.0 (`~/.local/bin/jdtls` launcher), on Temurin 25.0.5.1, java-debug 0.53.2 bundle loaded |
| TypeScript | typescript-language-server 5.3.0, TypeScript 6.0.3 (samples) / 5.9.3 (editora-website) |
| Python | pyright 1.1.414 (`pyright-langserver --stdio`) |
| Java project | this repository at `d5cf37a2f` (`origin/feat/ade`): one Maven root plus 4 nested Maven and 3 Gradle samples, all of which jdtls imports |
| TS / Python projects | `samples/debug/node` (6 `.ts` files), `samples/debug/python` (4 `.py` files); also `~/src/adl/editora-website` (81 source files plus `node_modules`) as a medium TypeScript data point |

**The launch command is the same as Editora's.** jdtls ran as Editora's
`JavaServerEnvironment.configure` builds the command: the launcher script with
`--java-executable=<settings JDK>` and, as `--jvm-arg=`, `-Djava.lsp.joinOnCompletion=true
-Djava.import.generatesMetadataFilesAtProjectRoot=false -Xmx2G -Xms100m -XX:+UseParallelGC -XX:GCTimeRatio=4
-XX:AdaptiveSizePolicyWeight=90 -Dsun.zip.disableMemoryMapping=true`, then `-data <dir>`. The launcher adds
`-Xms1G` itself, and Editora's later `-Xms100m` overrides it. The initialization options were the same too:
`autobuild` off, Editora's `settings.java`, `extendedClientCapabilities`, and the java-debug bundle. In Editora
the `-data` directory is `~/.editora/jdtls-workspaces/<sha256(root)[:16]>`
(`LspServerRegistry.workspaceDirName`). Because the name is a hash of the root path, **each worktree gets its
own workspace**, and that is what was measured. TypeScript and Python ran as `typescript-language-server --stdio`
and `pyright-langserver --stdio` (`LspServerRegistry` defaults).

**Method.** One client per server, all started within 0.1 s of each other. Each client:

1. sent `initialize`, `initialized` and `didOpen` for one source file (`JdtlsWorkspaces.java`, `shelf.ts`,
   `shelf.py`);
2. waited for the first `publishDiagnostics` on that file;
3. sent `workspace/symbol`, which JDT answers only once its indexes are ready (the reply always lined up with
   jdtls's own "Searching…" progress ending);
4. waited for 10 s of CPU quiet, then held the server idle for 120 s (30 s for TS and Python).

RSS (the whole process tree) and CPU time were read from `/proc` every 0.5 s. Each count ran in fresh worktrees
of `origin/feat/ade` with fresh `-data` directories. Afterwards every server, and every Gradle daemon a server
started (tagged with an environment variable), was killed by PID. The harness, the run scripts and the raw
results are in the session notes folder (`ade-lsp-bench/`). They are not in the repository.

**Sizes.** RSS is read in MiB; GB figures here are those MiB divided by 1,000. The difference (2%) is well
inside the run-to-run noise.

**Caveats.**

- The machine was shared and under varying load, so timings vary by about ±20% between runs. Five single cold
  jdtls runs gave first diagnostics in 5.0–8.1 s and index ready in 66–70 s.
- The 12-thread cap means that five concurrent servers were CPU-bound. On an 8-core laptop the slowdown will be
  worse.
- The TypeScript and Python samples are tiny. pyright on a large project was not measured.

## jdtls: 1, 3 and 5 worktrees at once (cold)

Per-server figures are a range across the servers. "Concurrent" is the sum over all servers at the same moment.

| Worktrees | 1 | 3 | 5 |
| --- | --- | --- | --- |
| `ServiceReady` (s) | 3.4 | 6.5–13.5 | 21.7–41.0 |
| First diagnostics on the open file (s) | 5.0 | 8.3–15.8 | 25.3–44.1 |
| Index ready (`workspace/symbol` answered) (s) | 67 | 95–208 | 148–207 |
| CPU-seconds to index ready, per server | 152 | 203–382 ¹ | 246–338 ¹ |
| Peak RSS per jdtls JVM | 1.89 GB | 1.94–1.97 GB | 1.93–1.97 GB |
| RSS per jdtls after index, and after 120 s idle | 0.99 GB | 0.93–1.19 GB | 1.16–1.31 GB |
| **Concurrent peak RSS** (with Gradle daemons) | 1.9 GB | **5.7 GB** | **9.2 GB** |
| **Settled total** (jdtls JVMs, then + the one Gradle daemon left) | 1.0 GB | 3.2 GB | 6.2 GB + 0.7 GB |
| Peak cores in use, all servers (10 s window) | 3.7 | 10.0 | 11.9 (the cap) |
| Disk: `-data` per worktree / total | 153 MB | 153 MB / 459 MB | 149–153 MB / 761 MB |

¹ Includes the server's Gradle daemon while it was still a child process.

What the table shows:

- **Peak memory is bounded by `-Xmx2G`.** Every jdtls peaked at 1.9–2.0 GB, while it was indexing. Afterwards
  RSS stays at 0.9–1.3 GB indefinitely: ParallelGC does not give committed heap back, and a full GC did not
  change RSS (see [Where the memory goes](#where-the-memory-goes)).
- **Concurrency changes speed, not memory per server.** At 3 and 5 the per-server memory is the same, but
  every start stretches. With five, the first diagnostics came 5–9× later and indexing finished 2.2–3.1× later
  than a single server's.
- **Idle jdtls is quiet.** It used 0.03 cores at idle.

### Gradle daemons

The repository's Gradle samples (`samples/**/build.gradle*`) make jdtls's Buildship importer start a Gradle
daemon, which takes **540–700 MB**. Five concurrent imports started **five daemons**. Gradle expired the extra
ones after 40–80 s, which left one. That daemon then outlives jdtls (default idle timeout 3 hours), and later
jdtls starts on any worktree reuse it. Starting the servers one after another avoids the transient extra daemons.

| Gradle state at start | `ServiceReady` | First diagnostics |
| --- | --- | --- |
| A compatible daemon already running | 3.1–3.4 s | 5.0–5.2 s |
| jdtls starts a daemon | 6.1–6.8 s | 7.6–8.5 s |
| First start ever (cold Gradle caches) | 15.7 s | 18.8 s |

## TypeScript and Python servers

| Server / project | Worktrees | First diagnostics (s) | RSS per server (process tree) | Concurrent total | Idle CPU |
| --- | --- | --- | --- | --- | --- |
| typescript-language-server, `samples/debug/node` | 1 | 0.58 | 565 MB | 0.57 GB | 0 |
| | 3 | 0.81–0.82 | 563–571 MB | 1.7 GB | 0 |
| | 5 | 1.19–1.21 | 559–573 MB | 2.8 GB | 0 |
| typescript-language-server, editora-website | 1 | 2.55 | 1,096 MB | 1.1 GB | 0.09 cores |
| pyright, `samples/debug/python` | 1 | 0.41 | 161 MB | 0.16 GB | 0 |
| | 3 | 0.46 | 159–174 MB | 0.49 GB | 0 |
| | 5 | 0.56–0.58 | 159–184 MB | 0.86 GB | 0 |

**typescript-language-server runs four processes:** the LSP wrapper (63 MB), a syntax tsserver, a semantic
tsserver and the typings installer (~100 MB). On editora-website these took 64, 188, 787 and 100 MB. The cost
is mostly fixed per server, so five servers on a tiny project still take 2.8 GB. On a real project the semantic
tsserver grows with the program, and it kept polling at about 0.09 cores while idle.

**pyright was the cheapest server measured**, but these samples say nothing about a large Python project.

Neither server writes a per-workspace index to disk.

## Restart after idle shutdown, and sharing between worktrees

All of these runs were single servers on the Editora repository.

| Scenario | `ServiceReady` | First diagnostics | Index ready | CPU-s | Peak RSS | Idle RSS | `-data` disk |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Cold: fresh `-data` (reference) | 3.4 s | 5.0 s | 67 s | 152 | 1.89 GB | 0.99 GB | 153 MB |
| **Restart on the same `-data`**, no Gradle daemon running | 1.3 s | 3.1 s | 4.2 s | 14 | 0.85 GB | 0.83 GB | 153 MB |
| Second restart, right away | 1.3 s | 3.1 s | 4.2 s | 9 | 0.34 GB | 0.32 GB | 153 MB |
| Copy of a warmed workspace used by another worktree | 6.8 s | 8.5 s | 68 s | 167 | 1.91 GB | 1.1 GB | 153 MB |
| Shared library index, first worktree (fills it) | 6.1 s | 7.9 s | 69 s | 165 | 1.95 GB | 1.15 GB | 153 MB + 127 MB shared |
| Shared library index, second worktree (already filled) | 6.1 s | 7.6 s | 64 s | 147 | 1.81 GB | 1.14 GB | **18 MB** |

- **Idle shutdown costs about 3 s** to first diagnostics and about 4 s to a full index, as long as the `-data`
  directory survives. A warm restart did not even need Gradle: the projects were already imported.
- **Restarting frees memory.** A fresh JVM on a warm workspace settles at 0.3–0.85 GB, against 1.0–1.3 GB for a
  server that indexed from cold. Shutting down a long-idle server and restarting it on demand therefore returns
  0.2–0.7 GB, on top of what is saved while it is down.
- **The index cannot be moved between worktrees.** Of the 152 MB in `org.eclipse.jdt.core`, 127 MB (84%) is
  library indexes: the JDK's `jrt-fs.jar` alone is 41 MB, and the rest is Maven and Gradle dependency jars.
  Only 15.5 MB is the project's own sources (the file names are CRC32s of the container paths, which is how the
  split was mapped). Even so, the copied workspace re-imported the project at its new path and spent the full
  ~67 s again. The expensive part is the project, not the libraries. **Seeding a new worktree's `-data` from the
  main checkout is not worth building.**
- **The shared library index saves disk, not time.** jdtls copies library indexes to
  `-Djdt.core.sharedIndexLocation=<dir>`, the property behind vscode-java's `java.sharedIndexes`, and reuses them
  from there. Disk per worktree fell from 153 MB to 18 MB (−88%), the shared folder held 127 MB, and the second
  worktree indexed only 7% faster with 11% less CPU. These runs had one server at a time. Two and three filling
  the folder at once are measured in the next section.
- **The Maven local repository is already shared.** m2e resolves against `~/.m2/repository`, so a worktree adds
  only a 60 KB `org.eclipse.m2e.core` folder. One plugin jar was downloaded once and then reused by every later
  run. `~/.gradle` is shared in the same way.

## Shared library index under concurrency (measured 2026-12-09)

The safety test before turning the shared index on. Fresh worktrees of `feat/ade` were used (5,940 Java files, the
same harness, `taskset -c 0-11 nice -n 10`, under the shared measurement lock). Every server got
`-Djdt.core.sharedIndexLocation` and its own fresh `-data`. Two and then three cold jdtls started at the same moment
on an empty shared folder. `load1` is the machine's load when the phase started. At D's end it rose to 6.2 from
the phase's own three servers, which is the reading E started under.

| Phase | load1 | First diagnostics | Index ready | CPU-s per server | Peak RSS | Peak cores | `-data` per worktree |
| --- | --- | --- | --- | --- | --- | --- | --- |
| A: 2 cold at once, empty shared folder | 1.6 | 11.0–11.8 s | 84–85 s | 180–199 | 4.4 GB both | 7.7 | 153 MB + 127 MB shared |
| B: warm restart of each, one after another | 3.9 | 3.1 s | 4.1–4.2 s | 8.7 | 0.41 GB each | 2.1 | 26 MB |
| C: a new worktree on the filled folder | 2.3 | 7.4 s | 65 s | 150 | 1.8 GB (2.3 GB + Gradle) | 4.4 | **18 MB** |
| D: 3 cold at once, empty shared folder | 2.4 | 16.8–20.8 s | 103–104 s | 207–227 | 6.2 GB all three | 10.6 | 153 MB + 127 MB shared |
| E: warm restart of each, one after another | 6.2 | 3.1 s | 4.1–5.1 s | 8.3–8.8 | 0.41 GB each | 2.1 | 26 MB |
| F: a new worktree on the filled folder | 1.9 | 7.4 s | 66 s | 150 | 1.8 GB (2.4 GB + Gradle) | 4.4 | **18 MB** |

- **Filling it concurrently is safe.** All 12 jdtls logs (`<-data>/.metadata/.log`, 601 entries) are INFO only:
  no warning, no error, no index exception. Every server, cold, warm or new, answered `workspace/symbol` with
  `java.util.ArrayList` (JDK) and `com.google.gson.JsonParser` (a Maven dependency). The folder two servers filled
  and the one three servers filled are **byte-identical**: the same 110 index files, the same SHA-256 each, 127 MB.
  No later run rewrote a file: the snapshots after B, C, E and F match the one before.
- **Concurrent cold starts cost what they cost without it.** Three at once: index ready in 103–104 s, 6.2 GB
  peak, 10.6 cores, against 95–208 s, 5.7 GB and 10.0 cores without the shared index (within the ±20% noise).
  So it is no reason to raise the cold-index cap.
- **A warm restart is still about 4 s**, on the same `-data`, with the shared folder in use.
- **A new worktree reuses the folder** at once: 18 MB of `-data`, and its `savedIndexNames.txt` lists only the
  project's 5 source indexes.
- **The workspaces that fill it keep their own copies until the next start.** A server that indexes a library
  before the folder has it writes the index into its own `-data` too (153 MB, as without the property, and
  `savedIndexNames.txt` lists 104–115 indexes). The next start on that `-data` drops the copies, down to 26 MB.
  So the saving lands on the second start of a filling worktree and on the first start of every later one.
- **`savedIndexNames.txt` is still written in every `-data`**, cold or warm, so the cold-index probe
  (`LspManager.coldStart`, which tests that the file exists) keeps its meaning: a new worktree on a filled folder
  still indexes its project for ~65 s and is rightly cold; a restart is warm.

## Where the memory goes

Measured on an idle jdtls after a cold index (RSS 1.02 GB):

| Part | Size |
| --- | --- |
| Committed heap (ParallelGC) | 510 MB |
| Live heap after a full GC | 240 MB |
| Metaspace (17k classes) | 83 MB |
| Threads (their stacks are in the last row) | 53 |
| Everything else (code cache, thread stacks, native) | ~430 MB |

A full GC (`jcmd GC.run`) left RSS unchanged at 1.05 GB, because ParallelGC keeps what it has committed. Two
other settings were tried, each on one cold server:

| Variant | Peak RSS (JVM) | Idle RSS | Index ready | CPU-s |
| --- | --- | --- | --- | --- |
| Editora's flags (ParallelGC) | 1.87–1.95 GB | 0.99–1.22 GB | 66–67 s | 149–152 |
| `-XX:+UseG1GC -XX:G1PeriodicGCInterval=30000 -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30` | **1.23 GB** | 0.98 GB | 70 s | 173 |
| `MALLOC_ARENA_MAX=2` | 1.87 GB | 1.22 GB | 66 s | 149 |

- **G1 cut the peak by about 650 MB** at the same indexing time, for 15% more CPU. With five concurrent
  servers that would be roughly 3 GB less at peak. It did not lower idle RSS: it stayed at 0.98 GB for 150 s with periodic GC on.
  This is a single run, so it is a lead to confirm before changing `JavaServerEnvironment.OPTIONS`, not a
  result.
- **Fewer malloc arenas did not help.** The native part is not glibc arena fragmentation.
- **Shutdown is the only lever for idle memory.** No GC setting lowered it below about 1 GB.

## Recommendations

### What counts against the cap

**One heavy slot is one live jdtls on a non-trivial project.** Budget it at 1.3 GB while it runs and 2.0 GB
while it indexes. Add one Gradle daemon (~0.7 GB) per machine when any imported project uses Gradle.

- **typescript-language-server and pyright stay outside the heavy cap.** Give them the same idle shutdown. If
  a later measurement on a large TypeScript monorepo shows the semantic tsserver above about 1.5 GB, count it as
  half a slot.
- **Other JVM servers** (Kotlin, Metals, lemminx for `pom.xml`) were not measured. Until they are, treat Kotlin
  and Metals as heavy and lemminx as light.

### Cap by machine RAM

The budget assumes language servers may use about a quarter of physical RAM. The rest is for Editora itself,
the agents, Maven and Gradle builds and the browser. The second limit, cold indexing at once, matters as much as
the first: the CPU saturates long before memory runs out.

| Physical RAM | Live heavy servers (cap) | Cold indexing at once | Worst case (all indexing, plus a Gradle daemon) |
| --- | --- | --- | --- |
| 8 GB | 1 | 1 | 2.0 + 0.7 GB |
| 16 GB | 2 | 1 | 1.3 + 2.0 + 0.7 = 4.0 GB |
| 32 GB | 4 | 2 | 2 × 1.3 + 2 × 2.0 + 0.7 = 7.3 GB |
| 64 GB and more | 6 | 2 (3 with 16 or more cores) | 4 × 1.3 + 2 × 2.0 + 0.7 = 9.9 GB |

As a formula: `cap = clamp(floor(0.25 × RAM / 2 GB), 1, 6)`. Cold indexing at once is 1 below 32 GB or below 8
cores, otherwise 2, and 3 at 64 GB or more with 16 or more cores. Cap at 6 even on large machines: beyond that the agents' builds and the CPU are the limit, not
RAM. A server that would go over the cap waits in a queue, and its status bar says so ("Java: waiting for a
free slot"). It should not start and then thrash.

**Queue cold indexing.** With one cold index at a time, the second worktree's jdtls does its 67 s after the
first one finishes. Five servers started at once each took 2.2–3.1× longer, so queuing finishes the last one at
about the same time and gives the first one its diagnostics 5–9× sooner. It also avoids the transient extra Gradle
daemons.

### Idle timeout

- **Keep `IDLE_EVICTION_GRACE` at 3 minutes** (`LspManager`, #669: a server is stopped 3 minutes after its
  root's last document closes). A restart costs about 3 s to diagnostics, and an idle jdtls holds 1.0–1.3 GB.
  A longer grace keeps that memory for little gain, and a shorter one makes tab churn restart the server.
- **Make agent use count as activity.** In ADE an agent can work in a folder through MCP (diagnostics,
  references, symbols) with no editor tab open. Any LSP request for the folder should reset its idle clock, and
  the server should be evicted once 3 minutes pass with no open documents and no requests.
- **When the cap is reached, evict the least recently used idle server at once.** It costs that folder about
  3 s when it is next needed.
- **Keep `-data` as long as the worktree exists.** The whole cheap-restart result depends on it. Delete it when
  ADE removes the worktree. Today the folder name is a hash of the path, so a removed worktree leaves 150 MB or
  more behind: `~/.editora/jdtls-workspaces` on this machine already holds 22 folders, 1.9 GB. The
  `lsp.clearJavaIndexCaches` sweep is the only cleanup.

### Cheap wins worth a follow-up

1. **Turn on the shared library index** (`-Djdt.core.sharedIndexLocation=~/.editora/jdtls-shared-index`): it
   saves 135 MB per worktree. Check first that two concurrent jdtls can fill it safely. **Done 2026-12-09**: safe
   with two and three at once ([results](#shared-library-index-under-concurrency-measured-2026-12-09)), built as
   described under [Implemented](#implemented).
2. **Measure G1 for jdtls** across a few runs and under concurrency. If a peak 650 MB lower per server holds,
   the 32 GB tier could take one more live server.
3. **Measure pyright and tsserver on large projects** before deciding they never count against the cap.

Items 2 and 3 were not built here; item 1 was built later.

## Implemented

Built on 2026-12-08 against `feat/ade` (`com.editora.lsp.LspSlots`, gated in `LspManager`). Tests: `LspSlotsTest`
(the caps, the queue, the index limit, with a manual clock) and `LspSlotsFxTest` (managers with fake sessions, no
jdtls).

- **One set of slots per process.** `LspSlots.machine()` is shared by every window's `LspManager` and every headless
  one a folder's `ProjectServices` holds. It is made at the first heavy server's start, never at launch, so a
  session with no Java project reads no memory size and starts no timer.
- **Heavy servers:** jdtls, Kotlin and Metals (`LspSlots.heavy`). Every other server, and a server whose tools run on
  another machine (a remote host, a container, WSL), never waits.
- **Caps** as recommended: `liveCap = clamp(floor(RAM / 8 GB), 1, 6)` and the cold-index cap from RAM and cores.
  The RAM is the size the machine is sold with: what the OS reports, rounded up to a multiple of 4 GiB, because a
  16 GB laptop reports 15.3–15.9 GiB and the plain formula gave it one slot. Cores are hardware threads
  (`availableProcessors`). Both are internal constants; the doc asks for no setting.
- **The gate is the start thread.** A session over the cap is made and cached as before, so the documents opened on
  it queue on it, but its start task parks in a FIFO queue instead of forking. Its status bar says
  "jdtls: Java is waiting for a free slot (2 of 2 heavy language servers are running)", or "… another project is
  still indexing" when only the index limit holds it (`lsp.status.waitingForSlot` / `waitingForIndex`, all eight
  catalogs). A window that joins a waiting server is told the same. When a slot frees, the start task runs again.
- **A slot belongs to the session, not the window.** A window or a headless manager that joins a running server
  takes no slot. The slot goes when the session dies or is disposed (`LanguageServerSession.SlotTap.ended`): idle
  eviction, shutdown, a restart, a crash, or a window closing with the last client.
- **Cold index.** A jdtls whose `-data` workspace has no saved index (`savedIndexNames.txt`) is cold, and so is every
  Kotlin and Metals start. A warm jdtls restart (about 4 s) needs a slot but no index permit, and may pass a cold
  start that waits only for the index, through a slot no one earlier in the line could use. The index permit goes
  back when the server is initialized, has said it is ready and has had no work open for 3 s, or has said nothing for
  30 s with work open (an End it never sent). The ready signal alone was not enough: jdtls says ServiceReady at about
  3 s and indexes for another minute.
- **An idle server is stopped at once when another waits for its slot**, as the idle-timeout recommendation asks: the
  least recently idle heavy server that every holder has let go of (each holder's 3-minute eviction timer is
  running). A server with an open document, a debug lease or another window's documents is never stopped for a
  waiter. `IDLE_EVICTION_GRACE` stays at 3 minutes.

- **The shared library index** (cheap win 1, 2026-12-09). Every jdtls Editora starts on this machine gets
  `-Djdt.core.sharedIndexLocation=<config>/jdtls-shared-index`, beside `jdtls-workspaces`
  (`JdtlsWorkspaces.sharedIndexFolder`, `JavaServerEnvironment.withSharedIndex`): `--jvm-arg=` on the jdtls
  launcher, a plain `-D` on a `java` command. A jdtls on a remote host, in a container or in WSL never gets it, and
  neither does a command or `JDK_JAVA_OPTIONS` that already sets the property, or a wrapper script.
  `lsp.clearJavaIndexCaches` deletes the shared folder only when no Java server uses any workspace (none of this
  process's claims, no workspace left after the sweep, none locked by another process), under the same lock that
  start-up claims take, so no jdtls starts filling it mid-delete. Otherwise it is kept and counted. Settings export
  leaves it out. Tests: `JavaServerEnvironmentTest`, `LspJdtlsCacheClearTest`, `LocalJdtlsSharedIndexFxTest` and
  `RemoteJdtlsFxTest` (a stand-in launcher, no jdtls).

### Not built here

- **Cheap win 2, G1 for jdtls:** needs several runs under concurrency; not measurable on the shared machine today.
- **Cheap win 3, pyright and tsserver on large projects:** a measurement.
- **Agent requests as activity:** an LSP request for a folder with no open document does not yet reset its idle
  clock.
- **Deleting `-data` with the worktree:** belongs to the M5 worktree removal (`AgentWorktrees`).
- **Spring Boot's language server** is a JVM server the doc did not measure; it stays light until it is.
