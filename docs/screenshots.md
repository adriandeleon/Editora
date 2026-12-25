# Screenshots

The website's screenshots, the README's hero and any picture for a bug report are taken from the real
window, headlessly, at twice the scene's size (DOCS-18, Pauta 6.2.0). Nothing is drawn by hand: after a UI
change, run the script again.

## The pieces

| Piece | Where | What it does |
| --- | --- | --- |
| Harness | `src/test/java/com/editora/ui/Shots.java` | Builds the window through `FxWindowFixture` (the production boot path the FX tests use) and runs a command script against it. Not a test; it never runs in the suite. |
| Script parser | `src/test/java/com/editora/ui/ShotScript.java` | Checks every line of a script before anything runs and fills in `${…}` values. |
| 2x helper | `FxTestSupport.writeShot` / `snapshotAtShotScale` / `renderAtShotScale` | Sets the window's render scale to 2 (so canvases such as the Project Map and the terminal rasterise at 2x) and snapshots with `Transform.scale(2, 2)`. The harness and the `shot()` helpers of `SplitViewFxTest`, `SplitPaneOverlaysFxTest` and `ColumnRulerPlacementFxTest` all use it. |
| Runner | `scripts/screenshots/Shoot.java` | A JDK source-launcher script: prepares a clean config folder, a scratch home and a workspace, applies the script's fixtures, and starts the harness once per script and theme. |
| Command scripts | `scripts/screenshots/**/*.txt` | One per batch of pictures: `docs/` (docs pages and the hero), `docs2/`–`docs9/` (later docs rounds, most of them debugger pages), `docs10/` (the language pages and the pages that had no picture), `docs11/` (the ADE window), `features/` (the features gallery) and `features/map/` (the Project Map spotlight). `sample.txt` is the smallest one. |

## Taking them

```sh
# once, and after any change to the app or the tests
./mvnw -o -q test-compile dependency:build-classpath \
    -Dmdep.outputFile=target/shots-classpath.txt -Dmdep.includeScope=test

java scripts/screenshots/Shoot.java docs/settings.txt          # one script, light and dark
java scripts/screenshots/Shoot.java --theme dark features      # a whole folder, dark only
java scripts/screenshots/Shoot.java --out ../editora-website/public/screenshots docs features
```

The docs pictures belong to this repository (`user-docs/screenshots/docs/`, embedded by the pages in
[`user-docs/`](../user-docs/README.md)); the features, map and hero pictures belong to the website. Shoot into the
website as above so its `npm run optimize:shots` crops and compresses them, then copy the changed
`public/screenshots/docs/*.png` into `user-docs/screenshots/docs/` and commit them here with the page that uses
them. The website takes them back with `SyncDocs`.

Run it with JDK 25 or newer from any directory; it finds the repository itself. The pictures go to
`target/screenshots/out/` unless `--out` says otherwise, the harness's stderr to
`target/screenshots/logs/<script>-<theme>.err`. A failed command prints `FAIL line N: …` and the script goes
on, so one missing button costs one picture; the run exits 1 when any command failed. `--verbose` prints every
command. Run one batch at a time: the scripts share the scratch home and the workspace.

To take a single picture in an FX test, set `-Deditora.test.shots=<dir>`: the three `shot()` helpers above write
their PNGs there, at 2x, and `ShotsFxTest` runs `sample.txt`.

## Where they go

Each script writes under `${out}` in the website's layout, so `--out <editora-website>/public/screenshots`
puts them in place:

| Output | Website path | Embedded by |
| --- | --- | --- |
| `docs/<name>.png`, `docs/<name>.dark.png` | `public/screenshots/docs/`, then `user-docs/screenshots/docs/` here | `![alt](/screenshots/docs/<name>.png "caption")` in a docs page; the dark twin is picked by theme |
| `features/<slug>.png` (+ `.dark`) | `public/screenshots/features/` | the features gallery |
| `map/<name>.png` (+ `.dark`) | `public/screenshots/map/` | the Project Map spotlight |
| `hero/editor.png` (+ `.dark`) | `public/screenshots/hero/` | the README and the home page hero (the website makes the `.jpg`/`.webp`) |

The harness writes lossless 2x PNGs. The website crops and palette-compresses them in its own build step
(about 3x smaller); that step belongs to the website repository.

## Writing a script

One command per line; `#` starts a comment. The ops are listed in `ShotScript.OPS`; the common ones:

| Op | Meaning |
| --- | --- |
| `set <key> <json>` | a settings.json value, before `start` (`set lspSupport false` — always say whether language servers run) |
| `size <w> <h>`, `start` | the window's size, then build and show it |
| `project <dir>`, `open <file> [line]` | open a project (in its own window) or a file at a line |
| `run <command.id>` | run a palette command |
| `type <text>`, `key <KEY> [S][C][M] [count]` | keys into the focused node (`focuseditor`, `focuslast`, `focussel <css>` first) |
| `keylater <KEY>` | one key whose handler opens a modal dialog (`key` would wait for the dialog to close) |
| `click <button text>`, `clicksel <css> [n]`, `menu <name>`, `menuitem <text>`, `popitem <text>` | press things |
| `settings <CATEGORY> [language]` | after `run view.settings`: a Settings page (`DEBUG`, `LSP`, …) and, on a page with a Language picker, the language to show (`go`, `rust`, `csharp`) |
| `ctxkey` | the Menu key / Shift+F10 at the focused node: opens its context menu (a synthetic key event cannot) |
| `wait <ms>` | let that much of the FX thread's pulses go by (for an outside process, such as a language server) |
| `waitfor <css>` | until a visible node matches, up to 60 s |
| `waittext <regex>` | until visible text in any window matches, up to 180 s (`waittext ^Suspended\b` after `run debug.start`); a picture of a debug session or a language server waits for it this way, so a run that never gets there fails instead of saving a picture of the wrong thing |
| `settext <css> [text]`, `retext <regex> => <text>` | blank or rewrite text that would date the picture |
| `shot <file> [x y w h]` | the main window with its popups and dialogs composited in, optionally cropped (logical pixels) |
| `winshot <file>`, `winshotp <file>` | the topmost other window (Settings, a dialog), without or with its popups |
| `propose <file>\|<old>\|<new>\|<why>\|<agent>` | an MCP agent's proposed edit of an open file, as `propose_edit` makes it (`\n` for a line break; needs `set mcpSupport true`) |

Values the runner fills in: `${workspace}`, `${out}`, `${suffix}` (`""` or `.dark`), `${config}`, `${home}`,
`${jdk}`, `${plugins}` (your `~/.editora/plugins`), `${javaDebugJar}`, `${fixtures}` (the script's folder) and
`${env:NAME}`. `ShotScriptTest` parses every shipped script, so an unknown op or variable fails the build.

Lines starting `#@` are fixtures the runner applies to the workspace before the script (`ShootTest` checks
them): `write <file> <text>`, `insert <file> <line> <text>`, `replace <file> <regex> => <text>`, `readonly <file>`,
`copy <fixture> <file>`, plus `trust none` (no trusted folders, for the trust question), `trust <folder>`,
`timeout <seconds>` (240), `http <port>` (the order server the HTTP Client shot calls) and `needs <tool>`
(printed: something the script cannot provide itself).

Three more set things up outside the workspace:

- `gpgkey <Name> [public]` makes a throwaway GnuPG key with no passphrase (`Name <name@example.com>`) in the
  scratch home's keyring, and with `public` deletes its secret part, so a file encrypted for it stays locked.
  The keyring is `home/ada/.gnupg-shots`, given to the app as `GNUPGHOME`; it is not `~/.gnupg` because gpg
  keeps the agent socket of a default home in one place per user, and the app would reach your own agent.
- `encrypt <file> <file.gpg|file.asc> <Name,Name|passphrase=word>` encrypts a workspace file for those keys
  (`_` for a space in a name), or with a passphrase, and deletes the plain file.
- `plugin <fixture folder>` copies a plugin folder into the config's `plugins/`, so the plugin is listed but
  not yet agreed to (`docs10/plugins.txt` shows its consent dialog).

`docs10/remote.txt` needs an SSH server, which the runner does not start: any `sshd` on `127.0.0.1:2222` that
takes the scratch home's `~/.ssh/id_ed25519`, a `Host staging` for it in that home's `~/.ssh/config`, and the
folder it opens in `SHOTS_REMOTE_DIR`. A user's own `sshd -f <config>` with its own host key, `UsePAM no` and
`Subsystem sftp internal-sftp` is enough. Delete the scratch `~/.ssh/known_hosts` before each theme, or the
host-key question does not come up.

### The ADE window

The ADE's pictures need chats that are actually running, so the harness has its own commands for them.
`docs11/ade.txt` uses them all. `docs11/ade-sidebar.txt` crops the sidebar with a chat in each state (waiting, working,
done, failed, a pull request) and again with the keyboard's row showing its actions; it made the redesign's P6
before and after pictures (`docs/images/ade-redesign-2026-12-12/p6-*.png`). `docs11/ade-turns.txt` takes the
transcript's turns, one at work and one finished, folded and opened (`clicksel .ade-work`), for the redesign's P2
pictures (`p2-*.png`); `retext` rewrites a `TextFlow`'s runs too, such as the work line's "Worked 0 s".
`docs11/ade-rail.txt` shows the side pane closed with the rail's badges, open, laid over the transcript at 1,000 px,
and the empty Run and Diff panes; it made P7's pictures (`p7-*.png` there). `docs11/ade-liveness.txt` takes P11's
(`p11-*.png`): a session at work with its row's ring and the header's pill held at the dim end of their pulse, and a
background session's row flashing as it finishes and as another begins waiting; `ademotion` holds the window's motion
clock still for each. `docs11/ade-jump.txt` opens
Jump To… (`aderun ade.jump`) over three sessions, one archived, and types words their transcripts hold; it made the
P10 pictures (`p10-*.png`, the harness's `.dark.png` renamed `-dark.png`). `docs11/ade-density.txt` shows one session
in Comfortable and again after `aderun ade.toggleDensity` in Compact, and `docs11/ade-reading.txt` one long answer at
the Wide reading width with `set uiZoom 125` (the harness applies a seeded `uiZoom` at `start`, as `App.start`
does); they made P12's pictures (`p12-*.png`).

| Op | Meaning |
| --- | --- |
| `fakeagent <fixture>` | before `start`: turns the agent on, with the stand-in test agent (`FakeAcpAgent replay`) in place of Claude Code; each chat's turn is played from the fixture's JSON lines, chosen by its prompt (the format is in `FakeAcpAgent.Replay`) |
| `ade <folder>` | opens the ADE window on the folder; from then on `shot`, `key` and `winshot` work on it, and the IDE window stays open out of the pictures |
| `adestart <folder>\|<yes\|no>\|<branch>\|<prompt>` | starts a chat as the New session dialog does: with or without its own worktree, on `agent/<branch>` |
| `adewait <STATUS> <title regex>` | until that chat is `WORKING`, `NEEDS_YOU`, `DONE`, `IDLE` or `FAILED`, up to 120 s |
| `adeopen <title regex>`, `adepane <pane>` | shows a chat, or a side pane with the focus in it (`diff`, `plan`, `tasks`, …) |
| `aderun <command.id>` | an ADE window command, not waited for (`aderun agent.newSession` opens its dialog) |
| `adefakepr` | before `ade`: the ADE's forge is the tests' fake one (`FakePrHost`), which answers what the script sets |
| `adesetupok` | before `ade`: the setup check of the New session dialog and the start screen finds every tool well, instead of probing this machine from the scratch home (where `gh` is signed in to nothing) |
| `adepr <OPEN\|DRAFT\|MERGED\|CLOSED> <number> <pass\|fail\|pending\|-> <title regex>` | the fake forge answers that pull request and its check; the chat is shown, so the window's watch reads it and its sidebar row shows it (a merged one is archived, as in the app) |
| `adeprnumber <number> <title regex>` | the chat's record names that pull request, which the window has not read (its row shows it dashed) |
| `ademotion pulse <phase 0-1>` or `ademotion flash <ms>` | holds the ADE window's motion clock (P11) still for the next pictures: at that point of the pulse's beat (0.5 is its dimmest), or that long after the newest row's flash began |
| `adestatus <STATUS> <read\|unread> <title regex>`, `adeunarchive <title regex>`, `adeready <title regex>` | the chat's record says that status and read mark; an archived chat comes back; the sidebar shows the chat ready to merge |

A fixture's edits go through the editor (`fs/read_text_file`, then `fs/write_text_file`), so they show in the
Diff pane and the turn summary as an agent's edits would. The worktrees are made beside the workspace
(`Editora-agent-<name>`); the runner removes them, with their `agent/*` branches, before each script, and
`#@ trust ..` trusts them.

## What makes two runs alike

- **A clean config folder** per script and theme, trusting the workspace and every `samples/debug/*` and
  `samples/build-tools/*` project.
- **A fixed home.** The app's home is `target/screenshots/home/ada`, its user name `ada`, and the harness
  rewrites that folder's real path to `/home/ada` in every label and text field before each picture. Most of
  the UI already shows the home as `~`.
  Your `~/.jkit` tools are linked into it, so the workspace's `.jkit.toml` finds its Maven instead of a red
  "not installed" badge in every picture.
- **A fixed workspace.** A clone of this repository at `home/ada/workspace/Editora` (on a `master` branch,
  origin pointed at GitHub, so Git Log has history), reset to its commit before every script; the debug
  sample's sources get a fixed modification time. Delete the folder to take a newer commit.
- **A release version.** A copy of `build-info.properties` without `-SNAPSHOT` goes first on the class path,
  so the toolbar shows no snapshot badge.

### What is not portable

- **Paths drawn outside a label or a text field** (the terminal's canvas, the Run console's command line) still
  show the scratch folder. The old harness hid it by running the app in a Linux user and mount namespace
  (`unshare -rm`, the scratch tree bind-mounted over `/home`); that only works on Linux, so the runner does not
  do it. For those few shots, crop the path out or retake them by hand on Linux the same way.
- **Tools** a script `needs` (jdtls, Delve, CodeLLDB, netcoredbg, Node.js with js-debug, the demo programs
  the Attach to Process shot attaches to) come from your machine, and their paths can show in the picture.
  `docs4/attach.txt` needs its demo programs started by hand before the run.
- **`${jdk}`** is the JDK the runner runs on; a Settings or Doctor shot that shows it shows your path.
