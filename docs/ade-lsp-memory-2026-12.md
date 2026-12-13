# ADE: language-server cost per worktree (measured 2026-12-08 and 2026-12-09)

The ADE profile gives each agent session on a Git project its own worktree, and milestone M2 makes project
services per folder, so every worktree can get its own language servers. The plan promises lazy start, idle
shutdown and a cap on concurrent heavy servers. This page supplies the numbers behind those three: what one, three
and five servers cost, what a restart after idle shutdown costs, and what can be shared between worktrees of one
repository.

The servers were started the way Editora starts them, by a small LSP client outside Editora. The caps built from
these numbers are described in [Implemented](#implemented). TypeScript and pyright on large projects were measured a
day later, in [Large projects](#large-projects-measured-2026-12-09).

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
- **TypeScript stays light up to a large monorepo, and past that it fails.** typescript-language-server used ~565 MB
  on the samples, 1.1 GB on a medium Astro site and **1.15 GB on Playwright** (1,422 files, 20 packages). Diagnostics
  came in 2–4 s, even five at once. On **VS Code** (12,622 files in one program) the semantic tsserver reaches Node's
  4 GB default heap in 20–60 s and aborts, with no diagnostics at all. Five at once peaked at **22.9 GB** on all 12
  cores, for nothing. With an 8 GB heap it works, but settles at 7.7 GB. Since 2026-12-09 Editora says so instead of
  restarting it, and offers a larger heap in one click ([Implemented](#implemented)).
- **pyright is small until something searches the whole project.** With a file open, or after a completion, it
  holds **0.4–0.5 GB** even on Home Assistant (21,000 files). The first workspace-wide request (Go to Symbol in
  Workspace, Find References, an agent's symbol search, Problems → Whole project) makes it parse every file and keep
  them: **1.5 GB on Django** (2,900 files; 2.9 GB checking the whole project), **3.3–3.9 GB on Home Assistant**.
  There it is pinned against Node's 4 GB heap. Five at once held **17–20 GB**. First diagnostics stay at 2–3 s.
- **G1 lowers jdtls's peak by about 0.6 GB (measured 2026-12-09).** With `-XX:+UseG1GC -XX:G1PeriodicGCInterval=30000
  -XX:MaxHeapFreeRatio=50` a cold index peaked at **1.2–1.6 GB** instead of 1.9–2.0 GB, in the same time and for no
  more CPU. Editora now starts jdtls that way, and a 32 GB machine keeps five live servers instead of four (a large
  pyright takes one of those slots). Details are in [G1 for jdtls](#g1-for-jdtls-measured-2026-12-09).
- **Recommendation:** count jdtls against the cap, and pyright on a project of **2,000 Python files or more** as one
  slot that never waits for an index permit. TypeScript stays outside on Node's default heap; a tsserver given a larger
  heap counts by its heap on a project of 2,000 TypeScript / JavaScript files or more. Allow **1 / 2 / 4 / 6** live heavy servers at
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
| TS / Python projects | `samples/debug/node` (6 `.ts` files), `samples/debug/python` (4 `.py` files); also `~/src/adl/editora-website` (81 source files plus `node_modules`) as a medium TypeScript data point. The large projects are in [Large projects](#large-projects-measured-2026-12-09) |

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
- The TypeScript and Python samples are tiny. The large projects were measured separately, on 2026-12-09.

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

**pyright was the cheapest server measured on the samples.** On a large project that changes, as the next section
shows.

Neither server writes a per-workspace index to disk.

### Large projects (measured 2026-12-09)

| Project | Size | Setup |
| --- | --- | --- |
| VS Code (`microsoft/vscode` at `2db3061a`) | 12,622 `.ts` files in `src/`, one program (`src/tsconfig.json`); a pnpm workspace of 72 packages | root dependencies only (`pnpm install --filter code-oss-dev`). Its `typescript` is the TypeScript 6 package, which ships no `tsserver.js`, so Editora names the one beside typescript-language-server (6.0.3) |
| Playwright (`microsoft/playwright` at `01d957d`) | 1,422 `.ts`/`.tsx` files in 20 packages, one `tsconfig.json` with path aliases | `npm ci`; its own TypeScript 6.0.3, as for a trusted folder |
| Home Assistant (`home-assistant/core` at `1628ac9e`) | 21,164 `.py` files | a venv with its 50 core requirements (101 packages) on Python 3.13; the integrations' own libraries not installed |
| Django (`django/django` at `772fe0a`) | 2,943 `.py` files | a venv with Django (editable), asgiref and sqlparse |

The clones were shallow, outside the repository, with one `git worktree` per server. `node_modules` and the venvs
were shared, as worktrees of one checkout would share them. Each server got Editora's settings:

- typescript-language-server: `tsserver.path`, automatic type acquisition off (so no typings installer runs), and
  inlay hints and code lenses off (the defaults).
- pyright: `disablePullDiagnostics`, `autoImportCompletions` and `autoSearchPaths` on, `python.pythonPath` set to the
  venv, and `diagnosticMode` `openFilesOnly`. `workspace` (Problems → Whole project) was run separately.

The client was the one above, with one change. After the first diagnostics, the jdtls method sends
`workspace/symbol`. For pyright that request turned out to be what makes it large, so pyright ran with four
follow-ups:

- nothing;
- an auto-import completion typed at the end of the open file;
- Find References on a widely used class (`HomeAssistant`, `QuerySet`);
- `workspace/symbol`.

"Busy until" is the start of the first 10 s window under 0.2 cores. The light servers poll, so jdtls's 0.05 was too
strict. The idle window was 60 s. RSS is the whole process tree. CPU-seconds are per server, up to the end of the
idle window, or up to the crash for a tsserver that died. Load1 is the machine's 1-minute load when the step
started. Each batch waited for load1 under 4 for 3 minutes. Within a batch, though, a step starts 20 s after the
previous one, so its load includes the servers that just ended.

**typescript-language-server** (open file `textModel.ts` / `page.ts`, then `workspace/symbol`)

| Project | Worktrees | First diagnostics (s) | Busy until (s) | Peak RSS per server | Settled RSS per server (semantic tsserver) | Concurrent peak | Settled total | CPU-s per server | Peak cores (10 s) | Load1 at start |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Playwright | 1 | 2.2 | 5 | 1.15 GB | 1.15 GB (0.87) | 1.1 GB | 1.1 GB | 5 | 0.4 | 1.6 |
| | 3 | 2.9–3.0 | 5 | 1.15–1.16 GB | 1.15–1.16 GB (0.86–0.88) | 3.5 GB | 3.5 GB | 7 | 1.8 | 1.4 |
| | 5 | 4.0–4.1 | 6–7 | 1.15–1.16 GB | 1.15–1.16 GB (0.87) | 5.8 GB | 5.8 GB | 9 | 3.8 | 1.3 |
| VS Code | 1 | none: tsserver died at 18 s | — | 4.65 GB | 0.07 GB (dead) | 4.6 GB | 0.1 GB | 56 | 3.8 | 4.3 |
| | 3 | none: died at 34–35 s | — | 4.58 GB | 0.07 GB (dead) | **13.7 GB** | 0.2 GB | 97–104 | **11.9** | 4.6 |
| | 5 | none: died at 53–59 s | — | 4.58 GB | 0.07 GB (dead) | **22.9 GB** | 0.3 GB | 112–129 | **12.1** | 4.9 |
| VS Code, `maxTsServerMemory` 8192 | 1 | 23.2 | 29 | 7.75 GB | **7.75 GB (7.47)** | 7.7 GB | 7.7 GB | 56 | 2.6 | 10.7 ¹ |

¹ Right after the five-server VS Code run, whose servers had just ended. The memory figures do not depend on load.

- **A large monorepo that fits is light.** Playwright's server takes 1.15 GB, most of it at the first diagnostics
  (1.1 GB at 2 s). Neither `workspace/symbol` nor a completion added anything measurable (with a completion:
  1.16 GB). Five at once stretch first diagnostics from 2.2 s to 4 s and use 3.8 cores for a few seconds. It is
  idle at 0.00 cores.
- **VS Code does not fit in Node's default heap.** Editora sends no `maxTsServerMemory`, so the semantic tsserver
  gets Node's default limit (4,288 MB here). VS Code's own scripts run their builds with `--max-old-space-size=8192`.
  The tsserver grows to 4.3 GB in 18 s and aborts with SIGABRT. typescript-language-server logs "[tsserver] Exited.
  Code: null. Signal: SIGABRT", and its syntax server goes with it. No diagnostics ever arrive. Editora reads that
  line as a crash (`TypeScriptQuirks.onLogMessage`) and restarts the server twice (`MAX_AUTO_RESTARTS`) before
  showing "keeps crashing", with no reason. So one worktree costs three 4.6 GB bursts of about a minute and ~150
  CPU-seconds, and then has no TypeScript support. Three or five worktrees at once fill all 12 cores and peak at
  13.7 and 22.9 GB.
- **With an 8 GB heap VS Code works, but costs 7.7 GB per worktree.** First diagnostics come in 23 s and the
  server is idle after that. That is four 2 GB slots' worth, for one worktree.

**pyright** (open file `homeassistant/core.py` / `django/db/models/query.py`)

| Project, follow-up | Worktrees | First diagnostics (s) | Busy until (s) | Peak RSS per server | Settled RSS per server | Concurrent peak | Settled total | CPU-s per server | Peak cores (10 s) | Load1 at start |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Home Assistant, nothing | 1 | 2.0 | 4 | 0.47 GB | 0.47 GB | 0.5 GB | 0.5 GB | 3 | 0.3 | 1.3 |
| | 3 | 2.6–2.7 | 5 | 0.47 GB | 0.47 GB | 1.4 GB | 1.4 GB | 4–5 | 1.2 | 1.1 |
| | 5 | 3.1 | 5–6 | 0.47–0.48 GB | 0.47–0.48 GB | 2.4 GB | 2.4 GB | 5 | 2.2 | 1.2 |
| Home Assistant, completion | 1 | 2.0 | 4 | 0.51 GB | 0.51 GB | 0.5 GB | 0.5 GB | 4 | 0.3 | 1.2 |
| | 3 | 2.4 | 5 | 0.50–0.51 GB | 0.50–0.51 GB | 1.5 GB | 1.5 GB | 5 | 1.3 | 1.4 |
| | 5 | 3.1–3.2 | 5–6 | 0.51–0.52 GB | 0.51–0.52 GB | 2.6 GB | 2.6 GB | 6 | 2.7 | 1.2 |
| Home Assistant, Find References | 1 | 2.0 | 30 | 4.02 GB | **3.33 GB** | 4.0 GB | 3.3 GB | 58 | 2.3 | 1.4 |
| | 3 | 2.4–2.5 | 42 | 3.97–4.06 GB | 3.27–3.32 GB | 11.8 GB | 9.9 GB | 83–84 | 7.9 | 1.6 |
| | 5 | 3.1 | 57–59 | 4.00–4.08 GB | 3.28–3.40 GB | **19.7 GB** | **16.7 GB** | 101–105 | **10.8** | 2.0 |
| Home Assistant, `workspace/symbol` | 1 | 2.1 | 33 | 4.08 GB | **3.85 GB** | 4.1 GB | 3.9 GB | 67 | 2.4 | 1.4 |
| | 3 | 2.4–2.6 | 46–47 | 3.99–4.03 GB | 3.85–3.86 GB | 11.7 GB | 11.6 GB | 98–101 | 8.0 | 1.9 |
| | 5 | 3.0–3.3 | 61–65 | 4.04–4.07 GB | 3.84–3.90 GB | **19.7 GB** | **19.4 GB** | 118–120 | **10.9** | 2.4 |
| Home Assistant, Whole project | 1 | 2.0 | 398 | 4.16 GB | **3.88 GB** | 4.2 GB | 3.9 GB | **652** | 2.6 | 2.1 |
| | 3 | 2.5 | 530–542 | 4.16–4.21 GB | 3.87–4.03 GB | 12.3 GB | 11.9 GB | 869–913 | 7.4 | 2.0 |
| | 5 | 3.1–3.2 | 733–746 | 4.11–4.16 GB | 3.87–4.04 GB | **20.3 GB** | **19.8 GB** | **1,120–1,176** | 9.9 | 2.4 |
| Django, nothing | 1 | 1.4 | 4 | 0.38 GB | 0.38 GB | 0.4 GB | 0.4 GB | 3 | 0.2 | 1.5 |
| Django, completion | 1 | 1.4 | 4 | 0.42 GB | 0.42 GB | 0.4 GB | 0.4 GB | 3 | 0.3 | 1.2 |
| Django, Find References (`QuerySet`) | 1 | 1.4 | 4 | 0.66 GB | 0.66 GB | 0.7 GB | 0.7 GB | 4 | 0.3 | 2.8 |
| Django, `workspace/symbol` | 1 | 1.6 | 7 | 1.50 GB | **1.50 GB** | 1.5 GB | 1.5 GB | 8 | 0.8 | 1.7 |
| | 3 | 1.8–1.9 | 7 | 1.49–1.50 GB | 1.49–1.50 GB | 4.5 GB | 4.5 GB | 10–11 | 3.0 | 1.4 |
| | 5 | 2.4–2.5 | 10 | 1.50–1.52 GB | 1.50–1.52 GB | 7.5 GB | 7.5 GB | 13 | 6.1 | 1.7 |
| Django, Whole project | 1 | 1.4 | 26 | 2.93 GB | **2.93 GB** | 2.9 GB | 2.9 GB | 40 | 1.7 | 1.3 |
| | 3 | 1.8–1.9 | 33 | 2.90–2.94 GB | 2.90–2.94 GB | 8.8 GB | 8.8 GB | 51 | 5.4 | 1.5 |
| | 5 | 2.3–2.5 | 45–47 | 2.86–2.92 GB | 2.86–2.89 GB | 14.4 GB | 14.4 GB | 67–71 | 8.5 | 1.7 |

- **What pyright holds depends on what it has been asked, not on what is open.** With one file open it parses that
  file and its imports: 0.47 GB on Home Assistant, 0.38 GB on Django. An auto-import completion barely changes
  that. The first request that needs the whole project makes it parse and bind every file of the root, and it
  keeps them. Go to Symbol in Workspace (`workspace/symbol`) does that, and so does Find References on a name that
  most files use (references are pre-filtered by text, so `QuerySet` on Django touched fewer files: 0.66 GB). So do
  Problems → Whole project and an agent's MCP `workspace_symbols` or `lsp_references`. The memory stays until the
  server stops.
- **On a large project that is more than a jdtls.** Django keeps 1.5 GB, and Home Assistant 3.3–3.9 GB. On Home
  Assistant pyright reaches Node's 4,288 MB heap. It logs "Emptying type cache to avoid heap overflow. Used 3682MB
  out of 4288MB" and parses on. A larger project therefore costs about the same 4 GB, not more.
- **The CPU is moderate and diagnostics do not suffer.** A workspace-wide parse of Home Assistant takes 60–120
  CPU-seconds, and five at once use 10.9 of the 12 cores for about a minute. First diagnostics still come in
  2–3 s, because pyright answers the open file before it parses the rest.
- **Problems → Whole project is the most expensive mode.** pyright then checks every file, not only parses it, and
  publishes diagnostics for all of them (21,170 files on Home Assistant). Django holds 2.9 GB instead of 1.5 GB.
  Home Assistant holds the same ~3.9 GB at the heap ceiling, but works for 6.6 minutes and 650 CPU-seconds, and five
  at once for 12 minutes at 9.9 cores. In ADE the headless folder managers keep it off (`HeadlessLspSetup`); only a
  window whose Problems view is set to the whole project turns it on.
- **Memory follows the file count.** At ~0.16 GB plus ~0.45 MB a file (Django), a workspace-wide parse holds
  about 1 GB at 2,000 files and 1.5 GB at 3,000. Home Assistant's 21,000 files hit the heap ceiling.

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
  0.2–0.7 GB, on top of what is saved while it is down. That was ParallelGC. On G1 a warm restart settles at
  1.0–1.05 GB and a cold-indexed server at 1.1–1.2 GB, so a restart returns little; shutdown still frees all of it
  ([G1 for jdtls](#g1-for-jdtls-measured-2026-12-09)).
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
  This was a single run. The repeated runs below confirm the lower peak, and a looser ratio removes the extra CPU.
- **Fewer malloc arenas did not help.** The native part is not glibc arena fragmentation.
- **Shutdown is the only lever for idle memory.** No GC setting lowered it below about 1 GB.

### G1 for jdtls (measured 2026-12-09)

Cheap win 2, measured as the rest of this page was: the same launch command with only the GC flags changed,
`taskset -c 0-11 nice -n 10`, fresh worktrees of `origin/feat/ade` (`42cac147d`) and fresh `-data` for every cold run,
and the Gradle daemons each run started killed by PID afterwards. The variants ran interleaved, and only when the shared
machine was quiet: load average under 4 for 3 minutes, no `perf-ab.sh` or `measure-startup.sh` running, and an
exclusive lock against the other sessions measuring language servers. Every run started at a load average of 1.2–4.0.
Idle RSS is read 120 s after the index was ready. RSS is the jdtls JVM's own; a Gradle daemon comes on top.

| Variant | Runs | Servers | `ServiceReady` (s) | First diagnostics (s) | Index ready (s), median | CPU-s, median | Peak RSS (GB) | Idle RSS (GB) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ParallelGC (Editora's flags until now) | single, cold | 6 | 6.0–7.1 | 7.7–8.9 | 70–75 (71) | 163–179 (165) | 1.91–1.94 | 1.20–1.34 |
| G1, `Min/MaxHeapFreeRatio=10/30` | single, cold | 3 | 6.0–7.2 | 7.9–9.7 | 71–83 (82) | 173–197 (196) | 1.21–1.44 | 0.96–1.02 |
| G1, periodic GC only | single, cold | 3 | 6.0–6.1 | 7.8 | 66–67 (66) | 136–138 (136) | 1.31–1.34 | 1.30–1.32 |
| **G1, `MaxHeapFreeRatio=50`** | single, cold | 4 | 6.0 | 7.7–7.8 | 67–68 (68) | 151–159 (153) | **1.27–1.56** | **1.16–1.18** |
| ParallelGC | warm restart | 2 | 1.3–1.7 | 3.3–3.9 | 5.2–5.5 | 15–18 | 0.85 | 0.81–0.82 |
| G1, `10/30` | warm restart | 2 | 1.3–1.4 | 3.1–3.3 | 4.2–5.2 | 14–15 | 0.99–1.23 | 0.87–0.94 |
| G1, periodic GC only | warm restart | 2 | 1.2–1.3 | 3.1–3.2 | 4.1–5.2 | 14–15 | 0.97 | 0.92–0.94 |
| **G1, `MaxHeapFreeRatio=50`** | warm restart | 2 | 1.2 | 3.1–3.2 | 4.1–5.1 | 14–15 | 1.05–1.10 | 0.99–1.05 |
| ParallelGC | 3 at once, cold | 4 × 3 | 10.9–18.3 | 13.5–21.4 | 101–158 (102) | 201–299 (208) | 1.90–2.00 | 1.19–1.53 |
| G1, `10/30` | 3 at once, cold | 4 × 3 | 11.2–21.8 | 14.9–24.4 | 101–168 (112) | 210–350 (241) | 1.27–1.84 | 0.98–1.09 |
| G1, periodic GC only | 3 at once, cold | 2 × 3 | 18.1–19.8 | 20.5–22.4 | 95–97 (96) | 174–193 (177) | 1.29–1.49 | 1.28–1.49 |
| **G1, `MaxHeapFreeRatio=50`** | 3 at once, cold | 2 × 3 | 12.8–20.6 | 15.3–23.4 | 98–186 (101) | 193–333 (208) | **1.24–1.56** | **1.12–1.22** |

Every G1 variant adds `-XX:+UseG1GC -XX:G1PeriodicGCInterval=30000` and drops ParallelGC's three flags. Three servers at
once, summed at the same moment:

| Variant | Peak, JVMs | Peak, with Gradle daemons | Idle, JVMs |
| --- | --- | --- | --- |
| ParallelGC | 5.5–5.8 GB | 6.2–6.4 GB | 3.7–4.3 GB |
| G1, `10/30` | 3.5–4.0 GB | 4.9–5.6 GB | 3.0–3.3 GB |
| G1, periodic GC only | 3.9–4.1 GB | 5.5–5.6 GB | 3.9–4.1 GB |
| G1, `MaxHeapFreeRatio=50` | 3.7–4.0 GB | 5.1–5.5 GB | 3.5 GB |

- **The lower peak holds.** Every G1 server peaked at 1.2–1.6 GB (one at 1.84 GB), against 1.9–2.0 GB on ParallelGC,
  whose adaptive sizing filled the 2 GB cap on every cold index. Three at once peaked about 1.8 GB lower in total.
- **The ratio decides the rest.** The single run's `10/30` held idle RSS lowest (about 1.0 GB), but its GC log shows
  why it cost 10–19% more CPU and time: it kept the heap so tight that G1 ran a concurrent mark about every 0.8 s
  (210–390 cycles in the first 180 s, against none for ParallelGC). With periodic GC alone the heap never shrank:
  715–825 MB committed for a 300 MB live set, idle RSS no lower than ParallelGC's. `MaxHeapFreeRatio=50` sits
  between them: no more time or CPU than ParallelGC (4% less wall time and 7% less CPU single, the same median
  three at once), and an idle RSS of 1.1–1.2 GB, under the 1.3 GB running budget, where ParallelGC reached 1.53 GB.
- **G1's pauses are shorter.** With GC logging on (three at once): 4–6 s of pauses in the first 180 s per server,
  longest 50–91 ms, against 11 s, longest 170–240 ms and 16 full GCs for ParallelGC.
- **A warm restart settles higher on G1:** 1.0–1.05 GB against 0.81 GB. ParallelGC with `-Xms100m` grows only to what
  a warm start needs; G1 sizes its young generation more generously. It is still under the running budget.
- **One server in about ten indexed 50–85 s late on both collectors.** It kept indexing at about 1.8 cores after its
  siblings had finished (ParallelGC 158 s, G1 159–186 s against 98–104 s). It is a property of three jdtls importing
  the same repository at once, not of the collector, and the cold-index queue avoids it.

**Decision.** `JavaServerEnvironment.OPTIONS` now gives jdtls `-XX:+UseG1GC -XX:G1PeriodicGCInterval=30000
-XX:MaxHeapFreeRatio=50` instead of `-XX:+UseParallelGC -XX:GCTimeRatio=4 -XX:AdaptiveSizePolicyWeight=90`. Editora's
own JVM made the same move (G1 with a 30 s periodic GC) after its own measurements. A collector the user names on the
command or in `JDK_JAVA_OPTIONS` keeps out all of G1's tuning, and a user's own Min or Max heap-free ratio keeps out
the ratio: a minimum above 50 beside our maximum would stop the JVM. The indexing budget drops from 2.0 to **1.6 GB**
(the highest peak seen with these flags was 1.56 GB). The running budget stays at 1.3 GB.

## The ADE's browser (measured 2026-12-10)

The Preview pane's browser ([ade-browser.md](ade-browser.md#as-built-b1)) is one headless Chromium per app, started on
first use. With Chrome 158 on Linux its tree holds **242 MB PSS** with one tab (13 processes; 273 MB on the very first
start, which also builds the profile). Each further chat's tab with a simple page adds **about 13 MB** (10–17 MB, one
renderer each). Summed RSS reads about 1.06 GB, but most of it is shared pages counted in every process, so PSS is the
number to budget. A real app's page costs more than the test page, as it would in any browser.

It is not counted against the heavy-server cap: it is one process for the whole app, it is never started on a project's
behalf, and it ends after 10 minutes with no use. On an 8 GB machine it is the size of one idle pyright.

In Editora's own heap, a tab's console and network log ([As built (B4)](ade-browser.md#as-built-b4)) is kept only for
a tab the user or the agent asked about. A full log of typical text is about **194 KB**. Its caps hold it to at most
15.5 MB even when every text is at its limit.

## Recommendations

### What counts against the cap

**One heavy slot is one live jdtls on a non-trivial project.** Budget it at 1.3 GB while it runs and 2.0 GB
while it indexes (1.6 GB on G1, which Editora uses since 2026-12-09). Add one Gradle daemon (~0.7 GB) per machine
when any imported project uses Gradle.

- **pyright on a large project is one slot** (measured 2026-12-09, [Large projects](#large-projects-measured-2026-12-09)).
  The first workspace-wide request leaves it holding 1.5 GB on Django and 3.3–3.9 GB on Home Assistant, and ADE
  agents make such requests all the time (`workspace_symbols`, `lsp_references`). Count it from **2,000 Python
  files** in its root, where that parse holds about 1 GB. Below that it stays near half a gigabyte whatever it is
  asked, and it must not wait behind a jdtls on an 8 GB machine. A full slot rather than half: at 1.5–4 GB it costs
  as much as a running jdtls or more, and whole slots keep the counting and the "2 of 2" status line exact. It never
  takes a cold-index permit. Its first diagnostics come in 2–3 s even five at once, and its parse happens later, on
  the first request that needs it, so a permit would only delay the diagnostics.
- **typescript-language-server stays outside the heavy cap.** A large monorepo that fits in Node's default heap
  costs 1.15 GB (Playwright) and almost no CPU. A project that does not fit (VS Code) gains nothing from a slot: its
  tsserver aborts at 4.3 GB whatever the cap. Editora used to restart it twice; since 2026-12-09 it says the server ran
  out of memory and offers a larger heap (cheap win 4, below). A server given a larger `maxTsServerMemory` counts as
  heavy, by its heap: VS Code then settles at 7.7 GB, four slots' worth.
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

**Revised for G1 (2026-12-09).** With jdtls on G1 the indexing budget is 1.6 GB, and the cap became the worst case
itself: the most servers, at most 6, for which the cold-index cap of them indexing (1.6 GB each), the rest running
(1.3 GB each) and one Gradle daemon (0.7 GB) fit in a quarter of RAM. That keeps 1 / 2 / 6 at 8 / 16 / 64 GB and
gives the 32 GB tier a fifth server: 3 × 1.3 + 2 × 1.6 + 0.7 = 7.8 GB of its 8 GB, where a sixth would need
9.1 GB. In between, 20 and 24 GB get 3 and 28 GB gets 4. A large pyright is one of these slots, budgeted as a running
server (1.3 GB) because it never takes an index permit. After a workspace-wide request it can hold more (1.5 GB on
Django, 3.3–3.9 GB on Home Assistant), so a 32 GB machine whose three running slots are large pyrights can pass its
quarter: the slot bounds how many there are, not what each one holds.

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
   the 32 GB tier could take one more live server. Done on 2026-12-09: it held, and it is built
   ([G1 for jdtls](#g1-for-jdtls-measured-2026-12-09)).
3. ~~Measure pyright and tsserver on large projects~~: done on 2026-12-09
   ([Large projects](#large-projects-measured-2026-12-09)). pyright counts from 2,000 Python files; TypeScript does
   not count on Node's default heap, and with a raised heap counts from 2,000 files.
4. **Say when tsserver runs out of memory, instead of restarting it.** On a project bigger than Node's 4 GB default
   heap the semantic tsserver aborts ("[tsserver] Exited. Code: null. Signal: SIGABRT") within a minute. Editora
   restarts it twice and then reports "keeps crashing" with no reason, after three 4.6 GB bursts. Recognize the
   abort, skip the auto-restarts, and name the cause, with a way to raise `maxTsServerMemory` for that project. A
   server with a raised heap then has to count as heavy, by its heap (2 GB a slot). **Done 2026-12-09**, with one
   machine-wide setting rather than a per-project one (see [Implemented](#implemented)).

Items 1, 2 and 4 were built later.

## Side sessions: a parent and four children (measured 2026-12-11)

[ade-side-sessions.md](ade-side-sessions.md) lets a chat start side sessions, each its own chat with its own agent
process and worktree. A family of a parent and four children on this repository, with the Claude Code CLI agent
(2.1.332, Haiku), is five `claude -p --input-format stream-json --output-format stream-json …` processes started as
`ClaudeCli` starts them:

| | Idle, before a prompt | After a turn | Peak during a turn |
| --- | --- | --- | --- |
| One process | 220–222 MB RSS, 147–149 MB PSS | 216–218 MB RSS, 136–139 MB PSS | 232–248 MB RSS |
| All five | 740 MB PSS | 685–691 MB PSS | |

- **The turn's work does not change it.** A one-word reply and a turn that ran Grep over `src/main/java` and Read a
  700-line file left the same memory. Grep and Read run inside the process: no ripgrep or shell child showed up.
- **Time to the parent's note** is the child's turn: 2.7–3.8 s for a one-word reply and 7.8–8.6 s for a Grep and a
  Read, five at once. One of the five took 206 s, an API stall rather than anything local. Editora's own part (a
  `git diff --numstat` and a transcript entry) is milliseconds.
- **What a family costs, then, is about 140 MB per live chat for the agent**, plus a worktree's language server if
  one starts: on this repository a jdtls, 1.2–1.6 GB at its cold-index peak with G1, which `LspSlots` caps as above. The
  family limit of four live children (S3) and the window's six live external agents bound the agents; the slots bound
  the servers.
- Not measured: the Editora JVM's own share per chat (its transcript model is bounded by `MAX_ENTRIES` and `MAX_CHARS`),
  and other agents' processes.

The script (Python, outside the repository) samples `/proc/<pid>/smaps_rollup` for each process and its children
every 250 ms, sends each the same prompt, and waits for its `result` event.

## Implemented

Built on 2026-12-08 against `feat/ade` (`com.editora.lsp.LspSlots`, gated in `LspManager`). Tests: `LspSlotsTest`
(the caps, the queue, the index limit, with a manual clock) and `LspSlotsFxTest` (managers with fake sessions, no
jdtls).

- **One set of slots per process.** `LspSlots.machine()` is shared by every window's `LspManager` and every headless
  one a folder's `ProjectServices` holds. It is made at the first heavy server's start, never at launch, so a
  session with no Java project reads no memory size and starts no timer.
- **Heavy servers:** jdtls, Kotlin and Metals (`LspSlots.heavy`), and pyright on a project of
  `LspSlots.LARGE_PYTHON_FILES` (2,000) Python files or more (`LspSlots.heavyWhenLarge`, added 2026-12-09). The count
  (`PythonProjectSize`) follows pyright's default excludes (hidden folders, `node_modules`, `__pycache__`,
  `site-packages`, any folder with a `pyvenv.cfg`), stops at the threshold, and gives up after 50,000 entries. It
  runs on the start thread, once per start: 8–18 ms on Home Assistant and Django, 0.1 s on VS Code's 30,000-file
  tree, at most about 0.3 s at the entry limit (a home folder). A large project's pyright takes a slot but never an
  index permit, and its waiting line names Python ("pyright: Python is waiting for a free slot …"). Every other server (TypeScript
  included), a pyright on a smaller project, and a server whose tools run on another machine (a remote host, a
  container, WSL), never waits.
- **Caps** as recommended: `liveCap = clamp(floor(RAM / 8 GB), 1, 6)` and the cold-index cap from RAM and cores.
  Since 2026-12-09 the live cap is the worst case that fits a quarter of RAM, with jdtls on G1
  (`LspSlots.RUNNING_MIB` 1.3 GB, `INDEXING_MIB` 1.6 GB, `GRADLE_MIB` 0.7 GB): 1 / 2 / 5 / 6 at 8 / 16 / 32 / 64 GB.
  A large pyright fills one of those slots at the running budget.
  The RAM is the size the machine is sold with: what the OS reports, rounded up to a multiple of 4 GiB, because a
  16 GB laptop reports 15.3–15.9 GiB and the plain formula gave it one slot. Cores are hardware threads
  (`availableProcessors`). Both are internal constants; the doc asks for no setting.
- **The gate is the start thread.** A session over the cap is made and cached as before, so the documents opened on
  it queue on it, but its start task parks in a FIFO queue instead of forking. Its status bar says
  "jdtls: Java is waiting for a free slot (2 of 2 heavy language servers are running)", or "… another project is
  still indexing" when only the index limit holds it (`lsp.status.waitingForSlot` / `waitingForIndex`, all eight
  catalogs). A window that joins a waiting server is told the same. When a slot frees, the start task runs again.
- **jdtls runs on G1** (`JavaServerEnvironment.OPTIONS`, 2026-12-09): `-XX:+UseG1GC -XX:G1PeriodicGCInterval=30000
  -XX:MaxHeapFreeRatio=50` replace ParallelGC's flags ([G1 for jdtls](#g1-for-jdtls-measured-2026-12-09)). A collector
  of the user's own keeps out all three tuning flags, and a heap-free ratio of their own keeps out ours. Tests:
  `JavaServerEnvironmentTest`.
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
- **Agent use counts as activity** (built after the caps, `LspAgentActivityFxTest`). Every request a session sends
  stamps its last-request time (`LanguageServerSession.track`: one volatile write, no allocation, no timer touched).
  When an idle-eviction timer fires, a request within the grace arms it again for the rest of a grace counted from
  that request, so a server goes once 3 minutes pass with no open document and no request, whichever manager (a
  window's, or the headless one an ADE folder's services hold) asked. `evictIdleHeavy` skips a server asked within the
  grace. The workspace-diagnostics long poll does not count: it asks again on its own.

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

- **tsserver out of memory** (cheap win 4, 2026-12-09). The abort is recognized from typescript-language-server's
  "[tsserver] Exited." log line (SIGABRT, or exit code 134; 0xC0000409 on Windows) or from V8's own stderr lines
  ("JavaScript heap out of memory", "Reached heap limit", "Ineffective mark-compacts near heap limit":
  `TypeScriptServer.tsserverOutOfMemory`, `TypeScriptQuirks`). The session is ended without the crash path, so it is
  not auto-restarted. Its tabs go quiet, the error and Doctor say "TypeScript ran out of memory on VS Code (4 GB heap)"
  and a prompt offers to raise the heap to twice what it had, at most half the machine's RAM
  (`TypeScriptServer.raisedMemory`), once per project and window (`TypeScriptMemoryOffer`). Accepted, the setting is
  saved and applied in every window, which restarts the TypeScript servers with it. The setting is
  **Settings → LSP → TypeScript → Maximum memory (MB)** (`typescriptMaxMemory`, 0 = Node's default, 1,024–65,536
  otherwise), sent as typescript-language-server's `maxTsServerMemory`, which it passes as `--max-old-space-size`.
  One setting for every project rather than one per project: ADE worktrees of the same repository would each need
  their own, and a project that needs 8 GB in one worktree needs it in all.
  The heap weighs in the slots (`LspSlots.heavyWhenRaised`, `LspSlots.weightOf`): a tsserver on Node's default heap
  never waits, and one with a raised heap takes `ceil(heap × liveCap / budget)` slots, where the budget is the quarter
  of RAM the caps are built from. At 32 GB (5 slots in 8 GB) an 8 GB heap takes all five, so it waits for the other
  heavy servers; at 64 GB (6 slots in 16 GB) it takes three. A weighted server waits in the same FIFO line and never
  takes an index permit. The waiting line names TypeScript.
  **Only a large project's tsserver is weighted** (follow-up, 2026-12-09): the heap is one setting for every project,
  and a small program never fills it, so a raised tsserver counts only on a root of `LspSlots.LARGE_TYPESCRIPT_FILES`
  (2,000) TypeScript / JavaScript files or more (`TypeScriptProjectSize`); below that it never waits, as on Node's
  default heap. The two measurements put the program at about 0.56 MB a file over a 0.35 GB base (Playwright: 1,422
  files, 1.15 GB; VS Code: 12,622 files, 7.5 GB), so it fills one slot's worth (1.6 GB at 32 GB) near 2,200 files; the
  threshold is pyright's, rounded down to that. The count takes `.ts .tsx .mts .cts .js .jsx .mjs .cjs` (declaration
  files included) and skips hidden folders, `node_modules`, `bower_components`, `jspm_packages` (tsconfig's default
  excludes) and `dist` / `out` (the same program again, built). Counted that way Playwright has 1,621 files (light)
  and VS Code 16,819. It shares pyright's walk (`SourceCount`: it stops at the threshold, and after 50,000 entries)
  and runs on the start thread only when the heap is raised. Tests: `TypeScriptProjectSizeTest`, `LspSlotsFxTest`.
  Tests: `TypeScriptOutOfMemoryFxTest` (a fake
  typescript-language-server that logs the abort or prints V8's line and exits 134; no restart, and the setting
  reaches `initialize`), `TypeScriptServerTest`, `LspSlotsTest`, `LspSlotsFxTest`, `LspCoordinatorCommandsFxTest`.
  typescript-language-server 5.3 itself stays alive after a SIGABRT (its exit code is null); the restart loop was
  Editora's own quirk reading the log line as a crash.

### Not built here

- **TypeScript weight by expected size:** a large project's raised tsserver counts its whole heap, though a
  3,000-file program holds about 2 GB of an 8 GB heap. Weighting by the smaller of the heap and the estimate would
  need more than two measured projects.
- **Deleting `-data` with the worktree:** belongs to the M5 worktree removal (`AgentWorktrees`).
- **Spring Boot's language server** is a JVM server the doc did not measure; it stays light until it is.
- **G1 beyond jdtls and this repository:** Kotlin's and Metals' JVM flags are unchanged, and the G1 numbers come from
  this one repository (5,940 Java files). A lower `-Xms` and other periodic-GC intervals were not tried; the warm
  restart that settles about 0.2 GB higher than on ParallelGC is the case to look at next.
