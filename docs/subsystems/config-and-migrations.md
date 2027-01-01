# Config and schema migrations

How Editora finds, reads, writes, and version-migrates its on-disk configuration. Back to [the docs index](../README.md).

The `config/` package (plus `config/migration/`) owns everything the editor persists between launches: preferences, per-window session state, recent files, and a handful of standalone stores (bookmarks, notes, breakpoints, SFTP connections, macros, plugin enable-state, projects). It is multi-window-aware, writes off the FX thread, and carries a per-file schema version so an upgrade or downgrade never loses or corrupts data.

## Config directory

Everything lives under one config directory. It is resolved by precedence, with the CLI flag winning over the environment, the environment over `--dev`, and `--dev` over the production default:

1. `--config-dir <path>` — the CLI arg, parsed by `App.configDirArg` (pure, unit-tested).
2. `EDITORA_CONFIG_DIR` — used verbatim as the config folder when set and non-blank.
3. `--dev` → `~/.editora-dev/` (the `App.devFlag`), so a development instance can't disturb production config.
4. `~/.editora/` (the default).

The env/default fallback is the pure resolver [`ConfigManager.resolveConfigDir(editoraHome, userHome, dev)`](../../src/main/java/com/editora/config/ConfigManager.java) — `editoraHome` (trimmed) when non-blank, else `userHome/.editora` or `userHome/.editora-dev`. `user.home` is the user profile on every OS, so this works on macOS, Linux, and Windows. The `--config-dir` precedence step is applied above this by the caller in `App`. Malformed input falls back to `.` (the current directory).

## File formats and layout

Two serialization formats, chosen per file:

| File | Format | POJO / store | Notes |
| --- | --- | --- | --- |
| `settings.json` | JSON | `Settings` | App-wide preferences. |
| `workspace-state.json` | JSON | `WorkspaceState` | The no-project window's session. |
| `projects/<id>.json` | JSON | `WorkspaceState` | One project window's session. |
| `windows/<uuid>.json` | JSON | `WorkspaceState` | An untitled "New Window" session. |
| `recent-files.json` | JSON | `RecentFiles.Stored` | Was a bare array (v0). One shared instance; remote entries kept. |
| `bookmarks.json` | JSON | `BookmarkStore` | Per-project buckets. |
| `notes.json` | JSON | `NoteStore` | Per-project buckets. |
| `reviews.json` | JSON | `ReviewStore` | Local [code review](code-review.md) threads, per repository (its canonical root); paths relative to it. |
| `breakpoints.json` | JSON | `BreakpointStore` | Per-project buckets: line breakpoints per file, and the method breakpoints and field watchpoints (`memberBreakpoints`, schema 4). |
| `history/index.json` + `history/index.json.recent.bak` + `history/blobs/` | JSON | `HistoryStore`, `HistoryDelta` | Local History; blobs gzip'd. The user's files, not configuration; left out of the export. The `.recent.bak` is part of the index (below), not a backup. |
| `connections.json` | JSON | `ConnectionStore` | SFTP connection metadata, no secrets. |
| `macros.json` | JSON | `MacroStore` | App-global keyboard macros. |
| `plugins.json` | JSON | `PluginStore` | Plugin enable-state and, per enabled plugin, the fingerprint of what its consent disclosed (schema 2). |
| `projects.json` | JSON | `ProjectManager.Index` | Projects index + open-window set. |
| `search-history.json` | JSON | `SearchHistory` | Find-in-Files history. One shared instance. |
| `agent-sessions.json` | JSON | `AgentSessionHistory` | AI Agent chat sessions. One shared instance. |
| `sessions/index.json` + `sessions/<id>.jsonl` | JSON, JSON lines | `session.SessionCatalog` (`SessionRecord`) | Every agent chat, the ADE's and the IDE's ([the session catalog](ai.md#the-session-catalog)), and each chat's transcript log. Versioned by its own `schemaVersion` (`SessionCatalog.SCHEMA_VERSION`, 2 since side sessions), not a `ConfigSchema` store; its shape is pinned in `StoreShapeGuardTest` all the same. An index from a newer build is copied to `index.json.v<n>.bak` before this build writes it. |
| `dictionary.txt` | plain text | (in-memory `Set<String>`) | User spell-check words, one per line. |
| `abbreviations.json` | JSON | `AbbrevStore` | App-global abbreviations. |
| `snippets/<language>.json` | JSONC | (`SnippetManager`, per window) | User snippets; versioned by a `schemaVersion` member beside the snippets (`SnippetManager.SCHEMA_VERSION`), not a `ConfigSchema` store. |
| `templates/<id>.json` | JSON | (`TemplateRegistry`, per window) | User templates; versioned by `schemaVersion` (`TemplateRegistry.SCHEMA_VERSION`), not a `ConfigSchema` store. |
| `sync/repo/`, `sync/backups/` | git clone, copies | — | [Settings sync](settings-sync.md): its clone of the user's repository, and copies of files a sync replaced. Not configuration; left out of the export. |
| `undo/<hash of path>.undo` | own format, gzip | `UndoSteps` | The undo steps around a file's saved text, used only for exactly that text (`SavedUndoStore`); only with `savedUndoHistory` on. |
| `recovery/<session>/<buffer>.rec` | own format | `RecoveryRecord` | Unsaved buffer text for [crash recovery](crash-recovery.md); unversioned, per process. |

On first launch after the format change, `SharedConfig.loadSettings()` converts a legacy
`settings.toml` when `settings.json` is absent. It reads the TOML through the ordinary versioned
migration pipeline, atomically writes the complete JSON replacement, and only then renames the TOML
file to `settings.toml.migrated` — it is never deleted, because the JSON is produced from the model
and so carries neither the comments of a hand-maintained file nor a key the model does not know.
If writing fails, the launch still uses the migrated in-memory values and leaves TOML for a retry;
if both files exist, JSON wins. Project-local `.editora/settings.toml` remains readable and is
converted by the explicit **Edit Project Settings** action, which keeps it the same way
(`SharedConfig.retireLegacyFile`).

## SharedConfig vs ConfigManager

The config is split in two so that multiple windows can run over the same preferences without clobbering each other:

- [`SharedConfig`](../../src/main/java/com/editora/config/SharedConfig.java) — the **app-wide** half: the `Settings` object, the bucketed stores (`BookmarkStore`/`NoteStore`/`BreakpointStore`/`HistoryStore`), `ConnectionStore`, `MacroStore`, `PluginStore`, the user spell dictionary, the three history lists (`recentFiles()`, `searchHistory()`, `agentSessions()`), and the `ProjectManager` index. A single instance is created once at startup and held **by reference** across every window. It owns the `ConfigWriter` (below) and the file-location getters (`getSettingsFile()`, `getBookmarksFile()`, …).
- [`ConfigManager`](../../src/main/java/com/editora/config/ConfigManager.java) — the **per-window** half: it owns only that window's `WorkspaceState` and the `workspaceStateFile` it lives in, and delegates everything shared to its `SharedConfig`. In single-window/test use a `ConfigManager` constructs its own `SharedConfig`.

So a `save()` from any window writes `settings.json` plus that window's session file without touching another window's in-memory copy.

### Changes reach every window

`Settings` is one object, but each window applies it to its own buffers and services. `SharedConfig.enqueueSettings(origin)` — the single point every save goes through — compares the serialized preferences with what all windows last applied (`markSettingsApplied()`, first called when a second window is built). When they differ it tells `WindowManager`, which re-applies them in every window except the one that saved (that one applied the change itself), after a short coalescing delay so a burst such as a Ctrl+wheel zoom costs the other windows one re-apply. A palette toggle, a key binding or any other command therefore needs no broadcast of its own; the update-check fields (`lastUpdateCheckEpoch`, `dismissedUpdateVersion`, `latestReleaseVersion`, `latestReleaseUrl`, `lastUpdateCheckOkEpoch`) are bookkeeping and never trigger one. The Settings window still calls `broadcastSettingsApplied()` directly, which applies everywhere at once and resets the baseline.

The abbreviations and the saved SFTP sites are edited as whole lists by each window's Settings page, so a change to either (`SharedConfig.saveAbbreviations` / `saveConnections` → `setOnStoreChanged`) makes `WindowManager` tell every open Settings window to re-read them (`SettingsWindow.syncStoreBackedEditors`) — the change can land while Settings has the focus, so the window's own focus listener is not enough. A keymap reload (`WindowManager.reloadSharedKeymap`) likewise refreshes every open Settings window's keymap combo, shortcut list, chord chips and Macros key-binding row (`SettingsWindow.syncKeymap`).

The recent-files list, search history and agent-session history are single instances too. Windows read and add to the same object, `WindowManager` refreshes every window's recent menu and query dropdown when one changes, and a window never binds a control to the shared list itself (it outlives the window) — `SearchCoordinator` keeps its own copy for the combo.

### Per-window session and per-project buckets

`ConfigManager.setWorkspaceStateFile(Path)` points a window at its session file (default `workspace-state.json` for the no-project window) and reloads it; `useDefaultWorkspaceStateFile()` returns to the default. The bucketed stores are keyed by a **project key** derived from the session file by the private `ConfigManager.currentBookmarkKey()`:

- `workspace-state.json` → `""` (the no-project / global bucket).
- `windows/<uuid>.json` (an untitled "New Window") → also `""` — every no-project window shares the global bucket.
- `projects/<id>.json` → `<id>`. **Only** a file directly under `projects/` gets its own bucket.

Windows on the same bucket each hold their own buffer for a file, and each buffer its own copy of the file's notes/bookmarks/breakpoints. A buffer therefore never writes its copy as the file's whole list: `ui/MarkMerge` keeps entries the buffer has not seen (another window's additions) and drops only what the buffer itself removed, and every rewrite is broadcast (`WindowManager.broadcastMarksChanged`) so the other windows' buffers on that file re-read the store.

`getBookmarks()`/`getNotes()`/`getBreakpoints()`/`getHistory()` each return the bucket for *this* window's key, so switching the session file automatically swaps which bookmarks/notes/breakpoints are visible. Deleting a project from the list ("Project: Delete") removes only its index entry and its session file: the notes, bookmark, breakpoint and history buckets stay under the project's id (derived from name + root, so re-adding the folder under the same name re-attaches them), and no retention or blob-collection pass looks at the project list. `SharedConfig.deleteBookmarksForProject(key)` and its twins still exist but nothing in the UI calls them.

Bookmarks were deliberately moved out of `WorkspaceState` into their own `bookmarks.json`. `SharedConfig.loadBookmarks()` runs a one-time migration on first launch (`migrateLegacyBookmarks` / `extractAndStripBookmarks`): it pulls the legacy `bookmarks` node out of `workspace-state.json` (→ `""`) and each `projects/<id>.json` (→ that id), strips the node, and writes `bookmarks.json` so the migration never runs again. This is field-level back-compat that runs *before* the versioned read path below, not a registered schema migration.

## ConfigWriter: off-FX-thread atomic writes

[`ConfigWriter`](../../src/main/java/com/editora/config/ConfigWriter.java) performs every config store write off the JavaFX thread on a single `config-writer` daemon thread. `run(task)` queues work that belongs with the writes in order with them (a comparison against the settings last written, a re-read of `settings.json`, a backup taken after a save).

The contract: callers serialize a **consistent snapshot to bytes on their own thread** (the FX thread is single-threaded, so reading the config POJOs needs no locking) and hand the immutable bytes to the writer. Each write is a **temp-file + fsync + atomic move** (`writeAtomic`), so a crash mid-write never leaves a half-written config, and a power cut does not bring the renamed file back zero-length on a filesystem that does not order data before the rename. A config file that is a symlink (a dotfiles repository managed with stow or chezmoi) is written **through** the link: the temp file is staged beside the real file and moved onto it, so the link stays a link.

Two paths:

- `enqueue(file, bytes)` — non-blocking and **coalesced per file** (latest bytes win), via `ConfigManager.saveAsync()` → `SharedConfig.enqueueSettings()`. This backs the frequent in-session save (`MainController.requestSave`).
- `flush()` — blocks until everything queued has landed, via `ConfigManager.save()` → `SharedConfig.flushWrites()`. This is the durable form used by quit (`persistSession`), one-off actions, and `exportConfig()`. `App.start` registers a JVM-shutdown flush.

`settings.json` and `workspace-state.json` have both async and sync save paths, and **both funnel through the one writer queue**. The three history lists (`recent-files.json`, `search-history.json`, `agent-sessions.json`) are queued on it as well, as an immutable snapshot serialized on the writer thread. Because a single thread keeps writes ordered, a stale async write can never land *after* and clobber a later durable one. Local History's `history/index.json` also uses that queue: it waits for the exact index snapshot to become durable before confirming a destructive file operation. Its blob GC is queued under the publication lock, before durable callbacks can start a newer snapshot; the history worker also queues GC under its publication lock so an older live set cannot overtake a new blob write. The index keeps its own books (`HistoryStore`): the maps it hands out store each file's list as an immutable copy and report every change to a ledger of the body hashes the index refers to (`HistoryHashLedger`: listed now, or dropped since the last index that reached the disk), so a save neither copies the whole index nor walks it for live hashes — the snapshot handed to the writer shares every project that did not change. A list is replaced, never edited in place (`bucket.get(path).add(…)` throws). That GC is throttled (`HistoryService.gcIfDue`, at most once per ten minutes) so a save does not walk the whole blob store; a skipped pass deletes nothing and the next one uses the live set of its own moment, while a purge (`localHistory.purgeFile` / `localHistory.purgeProject`) requests an immediate pass. Retention is applied to the whole index once per start, off the FX thread (`HistoryRetention.sweep`), not only to the file being saved; a file's newest revision, labelled revisions and pre-delete copies are exempt from the ordinary limits but expire after a longer lease (six times the age limit, at least 180 days). The per-project size limit is a soft one, measured as the uncompressed size of the project's *distinct* bodies (rows that share a body count once — `HistoryRetention.storedBytes`, checked per save through `exceedsBudget`); over it, a file above an equal share (`limit / files`) first sheds its own oldest revisions, then the globally-oldest go (`HistoryRetention.enforceProjectBudget`). The limits in force are stored with the index (`acknowledgedLimits`, schema 4) and restored at start, so a stricter limit that arrived without the user's confirmation stays held back across a restart (`HistoryService.awaitsConfirmation`). Revision bodies are synced before they are renamed into place, and at shutdown `SharedConfig` stops the history worker *first* — it finishes the records in flight and hands them over — and only then the writer, so the save made from the quit prompt reaches the index. On the UI side (`HistoryCoordinator`) a recorded revision is folded into its file's list on the FX thread with `HistoryRetention.fold` — a revision that only repeats the newest row is dropped, and auto-saves within `AUTOSAVE_COALESCE_MILLIS` of the row before them replace one another — and its callback is safe after the window was disposed (the revision still reaches the index; no panel is touched). Storage stays bucketed by the project of the window that saved, but everything that *reads* a file's history (the panel, a folder's listing, Recent Changes, relabel, purge) merges the file's key from every bucket, and every index change is broadcast so the other windows' panels refresh (`WindowManager.localHistoryChanged`). The text a session's first save replaced is recorded with reason `BASELINE`, the text Replace in Files found with `BEFORE_REPLACE` (both in the editor's form: `\n` only, no byte-order mark); a restore to disk waits for the copy of what it replaces to be durable (also while the feature is off) and, when the file is open in the window, goes into the buffer instead of underneath it. A failed record is reported once per window. Every other store (`bookmarks.json`, `notes.json`, `breakpoints.json`, `macros.json`, `abbreviations.json`, `connections.json`, `plugins.json`, `trusted-folders.json`), the projects index and `dictionary.txt` go through the same queue (PERF-01, Pauta 6.2.0). A save copies the store on the calling thread (`Snapshots.copy`: field by field, collections and records rebuilt, no JSON) and the writer serializes the copy, merges and writes it (`SharedConfig.writeStore`, `ProjectManager.saveQueued`); settings and sessions are copied the same way, and the comparison that tells the other windows of a preference change runs on the writer after the write, its answer handed back on the FX thread. The FX thread never waits: a save made there returns at once, and one made on any other thread (a test, a tool, the prefetch) waits for its write (`ConfigWriter.awaitQueued`) as the synchronous writes did. `flushWrites()` / `awaitWrites()` drain the queue and retry what failed; on the FX thread they are allowed only once `quitting()` (or `shutdown()`) said the app is quitting, and otherwise log SEVERE and fail an assertion. The quit's durability is `Application.stop()` → `SharedConfig.shutdown()`. These saves **never throw**: a failed write is logged and handed to the `setOnWriteError` handler, the change stays in memory and the same snapshot is written again later. Each `ProjectManager` save takes a generation, and a queued write whose generation has been overtaken writes nothing; `ProjectManager.delete` drops a queued write of the project's session and deletes the file on the writer thread. Dictionary words are appended (a removal rewrites the file) by a supplier that merges with what is on disk; words another process added come back to the shared set on the FX thread, unless the set changed since (a counter of changes is the generation guard), and the writer does not take their absence from a later copy of the set for a removal made here (`userDictionaryForeign`).

**A failed write is retried, not dropped.** A store is only written when it changes, so a write lost to a full disk or a briefly read-only folder used to stay lost until quit. `ConfigWriter` keeps the latest failed snapshot per file and writes it again after the next write that succeeds and on every `flush()` (so also at quit and at `shutdown()`); `flush()` returns false for as long as a file's latest write is still failed. Every store is queued now, so this covers all of them, `projects.json` and `dictionary.txt` included. A write that failed is reported once, by the write that met it; a save made off the FX thread waits for its own write without retrying earlier failures (`awaitQueued`), while `flushWrites()` and `shutdown()` retry them.

**Every store write is a "my changes only" write** ([`StoreSync`](../../src/main/java/com/editora/config/StoreSync.java)). For each file the process remembers what it last read or wrote. A save then (1) writes nothing when the store in memory is still that — so an incidental `saveAsync()` no longer rewrites `settings.json` from a copy loaded at start; (2) writes plainly when the file on disk is still the one it last saw; and (3) otherwise re-reads the file and applies only its own changes to it ([`StoreMerge`](../../src/main/java/com/editora/config/StoreMerge.java): per key, and per entry for the lists whose entries have an identity — notes by id, bookmarks and breakpoints by line, projects by id, macros by name, history revisions, recent files…). A file that was migrated, re-stamped or replaced by defaults when it was loaded counts as changed by that load and is written once. The `ConfigWriter` queue carries a supplier that does this on the writer thread and returns `null` ("nothing left for the writer to do"). A failure that happens before any handler is installed — the config is loaded before the first window exists — is kept by `ConfigWriter` and handed to the first handler; `WindowManager` in turn holds a failure it has no window to show in, and the first window reports it together with the load problems.

## More than one process on a config directory

`SharedConfig` shares the stores between the *windows* of one process. Two *processes* on the same
directory are a different matter, and are avoided where possible: `App.shouldForwardLaunch` hands **every**
launch to the editor already running on that config directory — a launch with files (new window), with
`--project` (that project's window), with `--new-file` (a new buffer in a new window), with `--diff-ui` (the
diff in a window of its own, `WindowManager.openExternalDiffUi`) or with nothing to open (the editor is
brought forward, `WindowManager.presentForExternalLaunch`) — unless it carries `--new-instance`, or
`--disable-plugins`, the way out of an editor that a plugin hangs at startup. That exception is on purpose
(decided 2026-11-13): the editor such a launch would be handed to is the hung one, so it keeps a process of
its own, and `pauta.json` lists the rule on handing launches over as unmet for it.
`--dev` and `--config-dir` do not opt out; they select which directory, and therefore which running editor,
a launch belongs to. A second JVM on `~/.editora` therefore needs `--new-instance` (or a launch that arrives
before the first process has published its endpoint, or cannot reach it).

A launch is only handed to a running editor that understands it. The endpoint file says what its process
handles (`accepts=any`, `opens=newFile,diffUi`, `holds=launches`), and `SingleInstance.start(…, Needs)` holds back a launch
that needs more: a build from before `--diff-ui` was forwarded, still running across an upgrade, would
acknowledge the launch and show nothing, so that launch starts its own process as it used to.

### Launches that wait: `--wait` and `-`

`editora --wait FILE`, `editora --wait --diff-ui LEFT RIGHT` and `command | editora -` stay connected to the
running editor until it answers (`HeldCommand`, run by `App.main` before the toolkit). Such a process never
becomes the editor. If none runs, it starts one in a process group of its own (`Relaunch.startSeparate`) and tries
again for up to 60 seconds, so Ctrl+C or closing the terminal ends the wait and not the editor.

- **On the wire** the request's first argument is `--hold`, after the same token check as any launch.
  `SingleInstance` keeps that connection open and passes a `HeldLaunch` to the listener; every other request is
  answered and closed as before. After the acknowledgement the client sends its standard input, if it was asked to, and
  the editor ends with `DONE` or `FAILED`. A connection that drops without either means the editor went away.
- **An older editor** does not publish `holds=launches` in its endpoint file. The command then says so and exits
  with status 1. It cannot start a process of its own, as other launches do: it is not an editor.
- **When it is over** is decided by `ui/LaunchWaits`, on the FX thread: each file (or the diff window) has been
  seen open and is now open in no window. What has opened is noted at once and what has closed is checked a turn later,
  so a tab closed in the turn it opened still counts, and one moved between windows does not count as closed.
- **Standard input** is read by `ui/PipedInput`, off the FX thread. Input that ends within a second and within 16 MB
  opens as an unsaved buffer; the rest is followed as a log (`LogViewerCoordinator.followInput`).
- **The answer must arrive.** `HeldLaunch.done` shuts down its output and then reads what the client still sends, for
  up to 5 seconds, before it closes: closing with unread input would reset the connection and lose the answer.

The exit status is 0 when everything was closed or the editor quit, 1 when the editor could not start or went
away, and 2 for a usage error. `HeldLaunchTest`, `HeldCommandTest`, `PipedInputTest`, `LaunchWaitsFxTest` and
`ExternalLaunchWindowFxTest` cover this.

## Options the command line does not know

`App.main` refuses an option Editora does not define before the GUI starts and before the launch can be
handed over: it prints `Editora: unknown option: <option>` and how to get help on standard error and exits
with status 2 (`App.unknownOption`, pure). One dash or two makes no difference. Ignored, a mistyped
`--config-dir` would start the editor on the real settings. Three kinds of argument are not unknown options:

- Every argument after `--` is a file, a `-` included; before it, a lone `-` means standard input. Every option scanner reads only what stands before
  `--` (`App.options`), so `editora -- --zen` opens a file called `--zen` and does not enter Zen mode.
- The JVM options a launcher can leave among the program's arguments (`--add-exports`, `--add-opens`, `-p`,
  `--enable-native-access`) are skipped by name with their value, in both forms (`--add-exports VALUE`,
  `--add-exports=VALUE`). The value is never opened as a file.
- A new option goes into `KNOWN_FLAGS`, `VALUE_OPTIONS` or `KNOWN_PREFIXES` in `App`, and into `helpText`;
  until it is there the launch is refused.

The launch calls `SharedConfig.claimInstance()` before any window is built, on its config-prefetch thread
(`App.loadForFirstWindow`), before the config is loaded. The claim is an OS file lock
on `<configDir>/instance.lock` ([`InstanceLock`](../../src/main/java/com/editora/config/InstanceLock.java)),
released by the operating system when the holder dies, so a crash never leaves a stale claim:

- **byte 0, exclusive** — held for life by the first process, the *primary*. There is no promotion: a
  secondary that outlives the primary stays a secondary.
- **byte 1, shared** — held for life by every secondary, so the primary can ask "is anyone else here
  right now?" by trying to take it exclusively.

`SharedConfig.isPrimaryInstance()` is the single source of truth derived from it:

- `WindowManager` shows a one-time warning in a secondary (`status.config.secondaryInstance`).
- Local-history blob GC runs only in the primary, and only while no secondary is alive
  (`mayCollectHistoryBlobs`, asked on the history worker right before deleting). GC deletes every blob
  outside *this* process's index, and another process's revisions are not in it.
- For the same reason GC never runs against an index that cannot be trusted (`HistoryIndexGuard`): when
  `history/index.json` is zero-length or missing — or loads but lists no revision at all — while
  `history/blobs/` still holds bodies (a leftover staging file is not a body), or when it did not load
  cleanly and no legible copy could be kept. A zero-length index beside stored bodies is reported as
  unreadable (and copied to `.corrupt.bak`) rather than read as "no history yet".
- An index that did not load cleanly (newer schema, unparseable, a skipped value) is kept beside the new
  one as `index.json.v<n>.bak` / `index.json.corrupt.bak` (a `.v<n>.bak` this build can read is restored
  first, see "Coming back from a downgrade"). A backup does **not** switch collection off: the body hashes
  it lists are read by pattern (`HistoryIndexGuard.backupHashes`, which also reads the rows of a torn file)
  and protected for as long as the backup is on disk. Only a backup that is *not a whole index* — torn,
  empty — keeps every body, for 30 days from when it was made (`INCOMPLETE_BACKUP_GRACE_MILLIS`): the rows
  past the tear are in no index any more, and the body files are the only way back to that text. A backup
  that cannot be read at all refuses collection.

**The Local History index and its delta** (`HistoryIndexFiles`, perf finding F6). Once `index.json` is 256 KiB or
more, a publication writes only `index.json.recent.bak`: the rows added and removed, per project and file, since
`index.json` was last written, and the hash of the `index.json` they were taken against (`HistoryDelta`). Both are
whole JSON documents written atomically and synced, so a crash leaves either file as it was or as it was meant to be,
never half; a revision is durable once the delta holding it is. The index is `(index.json ∪ added) − removed`, rows
compared whole, which is idempotent and does not depend on the exact index: a delta left beside an index rewritten
since (a crash between the two writes of a compaction, an older build that wrote only `index.json`) gives the same
rows. `index.json` is written whole ("compacted") and the delta emptied when a blob collection is due — a collection
runs only behind a publication that read both files — when the delta passes 64 KiB and an eighth of the index, when
the load changed the index (a migration), and at quit (`historyQuitting`; for older builds, not for safety).
Several processes merge as for any store, with what each last published as the common ancestor, under
`stores.lock`: while `index.json` is the one a process knows (its attributes, and the hash the delta names), the
delta files are merged three ways; otherwise, and for every compaction, whole indexes are merged, each file with its
delta applied — so a row only a delta lists is in every writer's ancestor, and another writer's purge of it is not
undone. A file or project one side no longer has is merged as one with no rows (`HistoryIndexFiles.mergeRows`): a
plain merge took it for a conflict that this process won whole, bringing back the rows the other had dropped. A
delta that cannot be read at load (a transient error) stops collection until a publication reads it, and is not
replaced before; a damaged one is kept as `.recent.bak.corrupt.bak`, whose hashes the backup scan protects. The
delta's name ends in `.bak` so that every build since 0.25 protects its bodies from collection (an older build run
after a crash, before the delta was folded in); this build leaves it out of the backup scan. The first attempt at
this (an append-only journal, reverted in #1757) is why: its rows were in no merge base, a read error or an
unreadable line froze its replay, and the quit could leave it unfolded.

A config that was never claimed (tests, embedders) counts as its own sole user, and a filesystem that
refuses locks degrades to "primary, alone".

**What two processes do to each other's data:** nothing destructive. Each process writes only what it
changed (`StoreSync`, above), under a short-lived lock on `<configDir>/stores.lock` so two read-merge-write
cycles cannot interleave. So a setting changed in one editor is no longer reverted by the other's next tab
switch, a project created in one stays in `projects.json`, notes, bookmarks, breakpoints, macros,
abbreviations, sites, recent files and Local History revisions from both survive, and `dictionary.txt` keeps
the words the other process added when one removes a word. Revisions another process added to the history
index are not in this process's memory, so the body hashes of exactly those rows are remembered
(`foreignHistoryHashes`, replaced by every index write that read the file) and excluded from this process's
blob collection. Collection is queued only behind a publication that looked at the file on disk: one that
was superseded before its turn, failed, or had nothing to write while the file had changed underneath knows
nothing of what the other process added since, and leaves the request pending for the next one that writes.
A list merged from two writers is this process's rows followed by the other's; `loadHistory` puts every list
back in newest-first order.

What remains: a process does **not load** the other's changes — it shows them after a restart — and when both
change the *same* setting or entry, the one saved last wins. The one-time notice in a secondary says so.
(The spawned-process ledger is per process — see
[LSP and DAP](lsp-and-dap.md#processregistry--processrunner).)

## Schema versioning and migrations

Every structured config file carries an integer `schemaVersion` field, and its owning POJO declares a `SCHEMA_VERSION` constant (the baseline is **1**). The [`config/migration/`](../../src/main/java/com/editora/config/migration) package drives reads through one engine.

### The registry: `ConfigSchema`

[`ConfigSchema`](../../src/main/java/com/editora/config/migration/ConfigSchema.java) is an enum, one constant per versioned file. Each carries three things:

1. The **current** version (the POJO's `SCHEMA_VERSION`).
2. The version to **assume when the file has no `schemaVersion` marker** — `1`, the pre-versioning baseline (a bare JSON array is detected as `0` instead, by `ConfigMigrations.versionOf`). `SETTINGS` also carries a small *evidence* table (`versionWithoutMarker`): a key that first appeared in version N proves the file is at least N, so a current-shape file that merely lost its marker resumes after the steps that are not safe to repeat instead of replaying all of them from 1.
3. An ordered map of **step `Migration`s** keyed by the version they upgrade *from* (`v → v+1`).

For example `SETTINGS` is currently at `Settings.SCHEMA_VERSION` (141; `121 → 122` turns `remoteExecution`
on once, `140 → 141` is the additive `buildBeforeRun`), with an additive identity step for
the Default JDK at `102 → 103` (also used by standalone Java files), `104 → 105` as
`retireUnusedSettingsKeys`, and an identity step at `105 → 106` for per-keymap key-binding overrides
(`keybindings`/`keybindingsMac` keep their place and now mean "the active keymap's"; `keymapKeybindings`/
`keymapKeybindingsMac` hold the other keymaps' and start empty; all four are replaced at `170 → 171` by
`keyBindingsByCommand`, which turns them into one set by command, `keyBindings` and `keyBindingsMacOnly`,
and is safe to repeat), and `106 → 107` as `blankFrozenDefaultUrls`
(`pluginRegistryUrl` and `mavenArchetypeCatalogUrl` are stored raw, blank meaning "the built-in default"; a
file that froze the built-in address goes back to blank, and the step spells those old addresses out so it
still recognises them after a default moves); `WORKSPACE` uses `11 → 12` for the per-run-configuration JDK
override; `PROJECTS` registers `1 → 2` as `seedOpenProjectIds`; and `RECENT` registers `0 → 1` as
`wrapRecentFilesArray`.

### The engine: `ConfigMigrations.readVersioned`

[`ConfigMigrations.readVersioned(file, mapper, defaults, schema)`](../../src/main/java/com/editora/config/migration/ConfigMigrations.java) is the single read path. It is mapper-agnostic, so the same migrations also process the legacy TOML file before conversion because `TomlMapper` produces ordinary Jackson nodes:

1. Missing → return `defaults` (after step 0 below). A file that **exists** but is empty, blank, or valid JSON that is not an object (`null`, a string, a number; a bare array only for `recent-files.json`) is damage, not a first run — typically a write the OS never flushed before a power cut, or a sync tool's placeholder. It is reported as `UNREADABLE` and copied to `.corrupt.bak` like an unparseable file.
2. Decode (`readText`) and parse to a Jackson tree. A leading UTF-8 byte-order mark is dropped and a byte that is not valid UTF-8 becomes U+FFFD (logged), so a file saved by another editor "with BOM" or in a legacy encoding costs at most one character, not every value in it. A file read with replaced bytes is reported as `ConfigLoadProblem.Kind.NOT_UTF8` and its original bytes are copied to `.corrupt.bak`, because the next save makes the replacement permanent; it is never write-protected. The Local History index is the exception: it gets the report but no copy (`ConfigSchema.keepsCopyOfUndecodableFile`), since any backup beside it suspends blob collection, and such an index still counts as intact.
3. `upgrade(schema, tree, mapper)` — read the stored version (`versionOf`), then `applySteps` runs the `from → to` chain in order (one registered step per version, throwing `IllegalStateException` if a step is missing), and stamps `schemaVersion` to the current version.
4. Merge the migrated object **onto `defaults`** via `mapper.readerForUpdating(defaults)`. So a purely additive new field just defaults when an old file is read.
5. A value of the wrong type (a hand edit such as `"showMinimap": "yes"`) costs only that top-level property: the merge is retried one property at a time, the bad one keeps its default, and every other property is still read.
6. Unparseable content or a misconfigured migration → fall back to `defaults` rather than crash.

Whenever content was not read as written, the original file is copied to `<name>.corrupt.bak` (a counter is appended when the name is taken; an existing backup with the same content is reused, so a store that stays damaged across launches is copied once) and the caller is told through the optional `Consumer<ConfigLoadProblem>`. `SharedConfig` collects these for its own files, for `projects.json` (`ProjectManager.loadProblems()`) and for every session file a `ConfigManager` reads; the first window built shows each one once as a status-bar error (`ConfigLoadMessages`), so it stays flagged in the message log.

Numeric setters that feed arithmetic clamp (`Settings.setTabSize`/`setFontSize`/`setFontZoom`), so an out-of-range value in the file loads as the nearest legal one rather than failing later.

A [`Migration`](../../src/main/java/com/editora/config/migration/Migration.java) is a `@FunctionalInterface` over the in-memory tree (`JsonNode apply(JsonNode)`). Keep steps pure and total: never throw on unexpected-but-harmless input, return the best tree you can. Make a step **safe to repeat** by checking for the shape it produces (`splitKeybindings` skips a file that already has `keybindingsMac`); when the target shape cannot be told apart from the source, add the next version's new key to the schema's evidence table.

A getter that *resolves* a blank value (`getAuthorName()` → the OS user, `getPluginRegistryUrl()` → the built-in registry) must not be what Jackson serializes, or the first save freezes the resolved value into the file: mark it `@JsonIgnore` and put `@JsonProperty` on the raw getter and the setter.

### Downgrade safety

If a file's stored `schemaVersion` is **newer** than this build supports (the user downgraded the app), `upgrade` throws [`NewerThanSupportedException`](../../src/main/java/com/editora/config/migration/NewerThanSupportedException.java). `readVersioned` then backs the file up to `<name>.v<n>.bak` (`ConfigMigrations.backup`, preserving any existing backup) and returns `defaults`. An older Editora never overwrites — and silently drops fields from — a newer config.

**Templates and snippet files** are the user's own files as much as the editor's, and they are versioned the same way with one difference ([`UserFileVersion`](../../src/main/java/com/editora/config/migration/UserFileVersion.java)). A template (`templates/<id>.json`) and a snippet file (`snippets/<language>.json`) carry `schemaVersion`; a file without one is version 1, and the marker is written the next time the editor saves the file (a snippet file keeps its comments: the marker is one more member, which the snippet reader and `saveUserSnippets` know is not a snippet). The editor never rewrites these files on its own, so a file from a **newer** Editora is not moved aside: it is left where it is for that newer Editora, a copy is kept beside it once (`<name>.v<n>.bak`, `UserFileVersion.keepCopyOfNewer`), nothing is loaded from it, and the user is told (`ProblemKind.NEWER_VERSION` for a template, `Problem.Kind.NEWER_VERSION` for a snippet file). Saving into such a snippet file is refused, and Settings Sync skips one (`SyncMerge.Skip.REMOTE_NEWER`). To change either format: raise its `SCHEMA_VERSION` and add the step (`TemplateRegistry.MIGRATIONS`, one per version below the current one; a snippet file's text is converted where it is read).

**Coming back from a downgrade** (step 0 of the read path, `ConfigMigrations.restoreSetAsideCopy`): before a store is read, a `<name>.v<n>.bak` whose `n` this build supports is looked for beside it. When the file left in its place is absent, empty, or holds nothing but defaults (ignoring its version stamp and `ConfigSchema.selfMaintainedKeys()` — update-check bookkeeping, the projects index's window set), the copy is moved back and the user is told (`ConfigLoadProblem.Kind.NEWER_COPY_RESTORED`). When that file has been changed since, there are two sets of data and no way to choose: the file in use is loaded, the copy stays, and the user is told once where it is (`NEWER_COPY_KEPT`; `reported-backups.txt` remembers what has been said). Without this, running an older build once left every store at defaults for good — nothing ever read a `.bak` again.

That guarantee holds when the backup itself fails (a read-only directory, or every backup name already taken): the problem is reported with no backup path, `ConfigLoadProblem.mustNotOverwrite()` is true, and `SharedConfig` then refuses to write that file for the rest of the session (`isWriteProtected`) — session files and `projects.json` included. The same applies to an unparseable file that could not be copied aside. The Local History index is the one exception — it is reported but still written, because its publication protocol must keep running; its revision bodies are protected instead by refusing blob GC (see the instance-lock section above).

### Worked examples

- **RECENT 0 → 1** — `recent-files.json` was a bare JSON array. `versionOf` reports a bare array as `0`; `wrapRecentFilesArray` wraps it into `{ "files": [ … ] }` (the `RecentFiles.Stored` shape), and `readVersioned` stamps `schemaVersion: 1`.
- **PROJECTS 1 → 2** — `seedOpenProjectIds` adds the multi-window `openProjectIds` set (when absent), seeding it from the single `activeProjectId` a pre-multi-window install tracked, so the previously-active project reopens as its own window. No active project → an empty set (the global window opens by default).

## How to add a migration

The short version is in [conventions.md → Config and schema](../conventions.md#config-and-schema). The full steps:

1. **Bump the POJO's `SCHEMA_VERSION`** (`Settings`, `WorkspaceState`, `BookmarkStore`, `ProjectManager.Index`, `RecentFiles`, …).
2. **Add one `v → v+1` entry** to that file's `steps` map in `ConfigSchema`. For a purely additive field (new field with a default), use `ConfigMigrations::identity` — the read path merges onto defaults, so the old file needs no transform; it just gets re-stamped. For a structural change, write a small pure `Migration` and register it (see `wrapRecentFilesArray` / `seedOpenProjectIds`).
3. Update the store's line in `StoreShapeGuardTest.PINNED` (the failing test prints it).
4. Done. The read path, version stamping, and downgrade backup are automatic once the step is registered.

**A field added to anything a store serializes needs a bump, even a purely additive one.** Every store type ignores unknown properties, so a build from before the field reads the file without complaint and writes it back without the field; only a newer `schemaVersion` makes it set the file aside instead. `StoreShapeGuardTest` pins each store's shape (property names of the root type and every nested Editora type, with enum constants) together with its version, and fails when the shape changes while the version does not — which is how `Bookmark.mnemonic` once shipped with `bookmarks.json` still at version 1.

If the change adds a **new Jackson-serialized type**, also add `opens com.editora.<pkg> to com.fasterxml.jackson.databind;` in `module-info.java`. The config package already has `opens com.editora.config to com.fasterxml.jackson.databind` (and `com.editora.vfs`/`macro`/`todo`/`externaltool` for the types those packages serialize through this engine).

## Projects

[`ProjectManager`](../../src/main/java/com/editora/config/ProjectManager.java) holds the projects index, persisted as JSON in `projects.json` (the inner `ProjectManager.Index`, schema **2**). A project is a named single folder; each project's session is a separate `WorkspaceState` JSON under `projects/<id>.json` (`ProjectManager.stateFile(project)`).

The index tracks the **open-window set** in `openProjectIds` (`""` = the global no-project window; an untitled window's `untitled:<uuid>` key also collapses to `""` for bucketing but is tracked here by its key) plus `activeProjectId` as the last-focused window. `markOpen`/`markClosed`/`setOpenWindows` mutate the set; it's restored on the next launch by `WindowManager.launch`. The `1 → 2` migration (`seedOpenProjectIds`) is what bridges pre-multi-window installs into this model.

When `projects.json` could not be read (unparseable, empty, or from a newer build), the open set in memory is the empty default, not "every window was closed". `ProjectManager.loadedIntact()` is then false and `save()` leaves the file alone — focus, open and close call it constantly, and none of them is a reason to write an empty index over a damaged one — until the user adds or deletes a project. `WindowManager.gcOrphanWindowSessions` (the launch-time sweep of `windows/<uuid>.json` files not in the open set) asks `openSetIsComplete()`, which is also false for as long as a `projects.json.corrupt.bak` / `.v<n>.bak` is kept: the windows that copy lists still have their session files.
