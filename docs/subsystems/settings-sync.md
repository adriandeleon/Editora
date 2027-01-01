# Settings sync

Settings sync keeps six kinds of user data the same on every computer that connects to one Git
repository of the user's: snippets, abbreviations, templates, the personal spell-check dictionary,
the key-binding overrides and the named keyboard macros (off by default).
It is off by default. The rationale for the design is in
[ADR 0012](../decisions/0012-settings-sync-git-transport.md).

## What is synced

| Data | File in the config directory | Merge unit |
| --- | --- | --- |
| Snippets | `snippets/<language>.json` | one snippet, by name (a `"disabled": true` mark is an entry too) |
| Abbreviations | `abbreviations.json` | one abbreviation |
| Templates | `templates/<id>.json` | the file |
| Personal dictionary | `dictionary.txt` | one word |
| Key bindings | none: part of `settings.json` (see below) | one chord of one keymap and platform |
| Macros | `macros.json`, without the last recording (see below) | one macro, by id |

The repository has the same paths, plus `editora-sync.json` (`{"formatVersion": 1}`), `.gitattributes`
(`* -text`) and a `README.md`; the key bindings are `keybindings.json` there. Nothing else is ever
written to it: `SyncCategory.owns` decides which paths belong to a category, and a path outside the
six is neither read nor pushed. The rest of `settings.json` (including which keymap is active),
themes, plugins and session files are not synced. The `sync*` keys in `settings.json`
describe one installation's connection and must stay local if settings are synced later.

## Key bindings

A rebind is stored in `settings.json` by command, per keymap, in `keyBindings` (and `keyBindingsMacOnly`
for the chords only a Mac can type; see [command-system](command-system.md)). `sync/KeybindingsFile`
renders exactly those two maps as the repository's `keybindings.json` — keymap, then `shared` or
`macOnly`, then command to its chords, sorted, an empty list being an unbind — and writes a merged file
back into them. The merge unit is one command of one keymap. Bindings travel per keymap, so a computer
running another keymap has them for when it switches; which keymap is active stays each computer's own
choice. The file is layout 2; a layout 1 file (by chord, apart for `windowsLinux` and `macOS`) written by
an older Editora is still read and converted, and an older Editora refuses a layout 2 file as newer.

`SettingsSync.LiveTarget` stands in for the file: it renders the text on the FX thread for a read,
compares it for the "still what I read" check, backs the old text up as `keybindings.json` in the
backup set, and on a write updates `Settings`, saves `settings.json` and rebuilds the shared keymap in
every window (`WindowManager.reloadSharedKeymap`). That rebuild — after a rebind, a reset, a keymap
switch or a hand-edited `settings.json` — calls `SettingsSync.keymapReloaded`, which marks sync dirty
when the rendered overrides differ from the last ones seen.

## Macros

`syncMacros` is off by default: a macro holds the text typed while it was recorded, and a computer that already
syncs must not start sending that by itself. `sync/MacrosFile` renders `macros.json` without the unnamed last
recording and without `lastId`, which belong to one computer; `FileSyncTarget.write` puts this computer's recording
back into the merged file, under another id when an incoming macro has taken its id. Ids are made from names (and the
last recording always starts as `unnamed-macro`), so two computers that never synced can have different macros with
one id: `MacrosFile.apart` gives the incoming one its own id, so neither is lost. `WindowManager.broadcastMacrosChanged`
marks sync dirty; `SharedConfig.reloadMacros` reads what a sync wrote.

## Pieces

- `sync/KeybindingsFile` — pure: the key-binding maps of `Settings` as `keybindings.json` and back.
- `sync/SyncMerge` — pure three-way merge of one file. Entries added, changed or removed on one side
  carry over; an entry changed differently on both sides keeps this machine's version and is reported.
  When only one side changed a file its text is taken whole, which keeps the comments of a snippet
  file. The dictionary and the abbreviation store are written in a canonical form (sorted words;
  pretty-printed JSON with line feeds), so equal data is equal bytes on every operating system.
- `sync/SyncEngine` — one fetch, merge, push round. Blocking and JavaFX-free.
- `sync/FileSyncTarget` — the config directory's side: reads the files, and writes changes only if
  the files still hold what the engine read. Files it replaces or deletes are first copied to
  `sync/backups/<timestamp>/` (ten sets are kept).
- `git/QuietGit` — the git runner: hooks off, no end-of-line conversion, no commit signing, and for
  automatic runs no prompt of any kind (`GitSafety.autoFetchEnv`).
- `sync/SyncAccount` — which GitHub CLI account a round signs in as (see "Signing in" below).
- `ui/SettingsSync` — the one service of the process (owned by `WindowManager`): triggers, the worker
  thread, reloading the stores of every window, status reporting.

## One round

The clone lives in `<configDir>/sync/repo`. Nothing but the engine reads it.

1. `git fetch`. A failure ends the round with nothing changed.
2. The working tree is reset to the remote branch. Its files are *theirs*; the live files are *mine*;
   the files of `refs/editora/base` are the *base*.
3. Every file of an enabled category is merged. A file that cannot be parsed on either side, or whose
   store was written by a newer Editora, is skipped: neither copy is touched.
4. If the result differs from the live files it is written (on the FX thread, see below).
5. The merged files are written over the working tree, committed and pushed. A push rejected because
   another machine pushed first restarts the round, three times at most.
6. `refs/editora/base` is moved to the pushed commit.

Git never merges. The base moves only at the very end, so a round interrupted anywhere (crash, quit,
failed push) is repeated by the next one: this machine's edits still differ from the base and are sent
again. Pointing the clone at another repository deletes the base, which makes the next round a first
sync.

The clone's `editora.baseCategories` names the categories the base stands for. The base commit also holds the files of
categories that were off here; those are not compared with, so a category switched on later starts as a first sync.

**First sync.** With no base, both sides look new: everything on both sides is kept, and a same-named
entry that differs keeps this machine's version. Connect runs `SyncEngine.preview` first and, when the
repository already has data, shows how much would arrive before anything changes.

**Guards.** A repository whose `formatVersion` is newer than `SyncEngine.FORMAT_VERSION` is left
alone. A round that would remove more than half of a category that has ten or more entries stops with
`NEEDS_CONFIRMATION`; the Settings page offers "Sync Anyway". This
is what keeps a truncated file on one machine from emptying every other one.

## Triggers and threads

`SettingsSync` runs a round five seconds after startup, thirty seconds after a local change
(`markDirty`), on the interval timer while a window is focused, and for `sync.now`. Only the primary
instance of a config directory syncs. Rounds never overlap; a request during a round runs one more
afterwards.

`markDirty` is called from `WindowManager.broadcastSnippetsChanged` (with a window as origin),
`broadcastUserDictionaryChanged`, `onSharedStoreChanged`, from the Settings pages that save or
delete a template or a dictionary word, and through `keymapReloaded` when the key bindings changed. A change made by hand-editing a file is picked up by the next
timer round.

The engine runs on the `settings-sync` thread. Writing the result happens on the FX thread
(`SettingsSync.LiveTarget`), where the stores themselves save, so a store cannot be writing the same
file at that moment; the "still what I read" check then catches an edit made during the round, which
ends it as `LOCAL_BUSY` and schedules another. After the write: snippets are re-read through
`broadcastSnippetsChanged(null)`, the dictionary through `SharedConfig.reloadUserDictionary`,
abbreviations through `SharedConfig.reloadAbbreviations` followed by `broadcastSettingsApplied`
(each buffer holds a copy of the map), key bindings through `WindowManager.reloadSharedKeymap`, and
open Settings windows refresh their Snippets, Templates and Keymaps pages.

Automatic rounds report a failure once per kind, as a status line, and show the "Sync ⚠" status-bar
segment until a round succeeds. They never open a dialog and never prompt for credentials. A round
the user asked for may use their credential helper.

## Signing in

Sync stores no credential: git signs in the way the user's git does. One case needs help. With two
accounts in the GitHub CLI (`gh auth switch`), the helper `gh auth setup-git` installs hands git the
token of whichever account is *active*, so a sync repository of the personal account is refused for as
long as the work account is the active one.

For an `https://` repository on a host gh has an account for, `SyncAccount.choose` therefore finds out
which of gh's accounts can read the repository — one `git ls-remote` per account, each able to use
nothing but that account — and stores its login in the clone's own configuration (`editora.syncAccount`).
Every round then runs git with the user's credential helpers for that host replaced by a shell helper
that prints `gh auth token --hostname <host> --user <login>` (`SyncAccount.credentialConfig`, added
through `QuietGit.with`). Editora never reads the token.

The search runs once per session while no account is stored, and again after a round that could not
fetch or push (then the stored account is tried first). An account gh no longer has is forgotten;
finding none changes nothing, and git signs in as it always did. The login leaves with the clone on
Disconnect and is dropped when the clone is pointed at another repository. An SSH URL, another
credential helper or a missing gh are not touched. The Settings page names the account under Status.

## Changing it

- A new category: add it to `SyncCategory`, give `SyncMerge.parse` its entries and `assemble` its
  merge, a reload in `SettingsSync.reload`, a `markDirty` call where the store saves, and a setting.
- A change to the repository layout that an older build would misread: bump
  `SyncEngine.FORMAT_VERSION`.
- A category that is not a file of its own: override `read`, `current`, `write` and `backupTo` in
  `SettingsSync.LiveTarget`, as the key bindings do.
- Tests: `SyncMergeTest` and `KeybindingsFileTest` (pure), `SyncAccountTest` (real git, a stand-in gh), `SyncEngineTest` (two config directories and a bare repository, real
  git), `SettingsSyncFxTest` (a real window against a second machine).
