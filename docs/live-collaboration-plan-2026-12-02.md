# Live collaboration — plan (2026-12-02)

Two or more people, each running their own Editora, edit the same document at once. Every keystroke shows up
in the others' editors within a fraction of a second, and each person can see where the others are: their
carets, their selections, and the parts of the file they are changing.

This is a plan, kept as the work goes. Phases 0–2 are built (see [Phases](#phases)); phase 3, the network, is
next. adl's decisions are listed at the end under [Decisions](#decisions) and written into the plan.

## What exists today that this builds on

| Piece | Where | How collaboration uses it |
| --- | --- | --- |
| One document, two views | `EditorBuffer.area` / `area2`, `CompletionUndoFactory.forDocument` | A split already has two views of one document sharing one undo history. A remote peer is a third "view" that lives on another machine. |
| Change batches | `multiPlainChanges`, `LineMarkTracker.settle` | Every edit, including a multi-caret edit or a formatter's edit set, arrives as one batch of replacements. A batch maps directly onto one sync operation. |
| Edits kept out of undo | the `logView::adjusting` predicate passed to `CompletionUndoFactory` | The same hook keeps a remote peer's edit out of the local undo history. |
| Undo entries moved past foreign edits | `undo/ImportUndoRebase`, `BudgetedChangeQueue` | Already rebases undo entries past auto-import edits. Generalised, it moves local undo entries past remote edits, so Ctrl+Z undoes only your own typing. |
| Marks that follow edits | `LineMarkTracker`, `ReviewAnchors`, `NoteAnchors`, `FoldManager` | Bookmarks, breakpoints, notes, folds and review threads already follow any batch; remote edits arrive as batches, so they keep working unchanged. |
| Canvas overlays | `OverlayLayer`, `OverlayPalette`, `CanvasGuards`, `AfterLayoutPaint` | Remote carets, selections and name flags are drawn on an overlay: no scene-graph node per peer. |
| Scrollbar stripe, minimap | `DiagnosticStripe`, `StripeFrame`, `minimap/` | Where each peer is, at a glance, in the scrollbar and the minimap. |
| Minimal edit from whole text | `editops/WholeDocumentEdit`, `replaceVisibleTextLater` | A host-side reload, format or snapshot resync becomes the smallest edit rather than a whole-document replace. |
| WebSocket server | `mcp/ide/WebSocketServer` (loopback, RFC 6455, size and connection limits) | The framing and limits are reusable; collaboration adds TLS and a non-loopback bind. |
| SSH client | `vfs/SshClients`, `SshExecProcess`, `process/RelayPortForward` | Later: a relay started over SSH on a host both people can reach, with no open ports. |
| Normalised text | `editops/LineEndings` (the document always holds bare `\n`) | Peers exchange `\n` text only; the host re-applies its file's line ending on save. |
| Privacy guard | `EncryptionState.isEncrypted()` ([encryption](subsystems/encryption.md#the-privacy-guard)) | An encrypted buffer can never be shared. |

Nothing in the code base mentions collaboration, presence or CRDTs yet.

## The model

**One host, any number of guests.** The person who starts the session is the host. The file lives on the
host's disk, and the host's Editora is the authority for it:

- It orders every edit (gives it a revision number) and forwards it to the guests.
- It saves the file, keeps Local History and crash-recovery copies, and runs the language server.
- Its file watcher still notices outside changes; a reload becomes an edit like any other.

A guest's buffer holds the same text, kept in step with the host's. Saving on a guest asks the host to save.

```mermaid
sequenceDiagram
    participant A as Guest Ana
    participant H as Host
    participant B as Guest Ben
    A->>H: op (based on rev 41)
    B->>H: op (based on rev 41)
    H->>H: rev 42 = Ana's op
    H->>H: rev 43 = Ben's op, transformed past rev 42
    H-->>A: ack 42, then rev 43
    H-->>B: rev 42, then ack 43 (Ben transforms rev 42 past his pending op)
```

### Why operational transformation, not a CRDT

The host is needed anyway — it owns the file, the disk and the language server — so the sync algorithm can
lean on it. With a central sequencer, plain-text operational transformation is small and well understood (the
Jupiter / `ot.js` client: *synchronised*, *awaiting ack*, *awaiting ack with a buffer*). Each client keeps at
most one operation in flight and one buffered; the host transforms an incoming operation past the revisions
the guest had not yet seen.

A CRDT would let peers edit without a host, but:

- It keeps per-character metadata: on a 16 MB file (the editor's own limit) that is several times the text.
- There is no mature Java implementation; Yjs, Automerge and diamond-types are JavaScript or Rust.
- Without a host, nobody owns saving, the language server or Local History, and those would need designing
  too.

The operation type and the protocol hide the algorithm, so a CRDT could replace it later without touching the
editor side.

### The operation

A sequence of *retain n*, *insert text* and *delete n* over UTF-16 code units — the units RichTextFX positions
already use, and the same on every peer because every peer is Java. One RichTextFX batch becomes one
operation, so a multi-caret edit, a Vim `.` repeat or a formatter's edit set is a single revision and is
transformed as one. Two inserts at the same position are ordered by revision (the host decides), so all
peers agree. An operation never splits a surrogate pair because it is made from real edits; the transform
keeps that true.

## What people see ("who is editing which part")

Each participant has a display name (default: Git `user.name`) and a colour from a fixed palette of eight,
chosen to contrast with the current theme's background and to differ from its accent, error and warning
colours. Colour is never the only signal: every marker has a name nearby or on hover.

In the text:

- **Remote carets** — a 2 px bar in the peer's colour, with a small name flag above it. The flag shows while
  the peer is typing or moving, fades after three idle seconds, and comes back on hover.
- **Remote selections** — a translucent fill in the peer's colour, under the local selection.
- **Recent edits** — text a peer changed in the last few seconds is tinted in their colour, fading out. This is
  the "who is editing which part" signal while it happens.
- **Line attribution** — a thin bar in the gutter, in the author's colour, on lines a peer changed in this
  session; hovering it says "Ana · 12 s ago". It is session-only, not Git blame.

Around the text:

- **Scrollbar stripe and minimap** — each peer's caret as a coloured tick, and their visible range as a
  faint band, so you can see that Ben is working three screens down.
- **Tabs** — coloured dots on a tab for each peer who has that file open; the dot is solid for the file they
  are in now.
- **Project tree** — the same dots on files, so you can find where people are.
- **Status bar** — a session item ("Shared · 3"); clicking it opens the Participants panel.
- **Participants panel** (a tool window) — each person, the file and line they are on, their role, and
  actions: Go to, Follow, Make viewer / editor, Remove (host only).
- **Follow** — your editor follows a peer: the file they switch to and the part they scroll to. Typing,
  clicking or scrolling yourself stops following, with a notice saying so.

Presence (caret, selections, viewport, active file) is sent at most about 20 times a second per peer,
coalesced, and tagged with the revision it was taken at, so a receiver transforms it past any edits it has
already applied. A guest's selection also rides on each edit it sends, and between edits is sent only while
nothing is in flight (otherwise it waits for the ack), so the host never reads it against the wrong document.
Through inserts a marker lands in the same place on every peer. A marker inside text one person deletes while
another types into it can end up on either side of the new text, depending on the order edits arrived; the
next presence message puts it right.

## Applying a remote edit

This is where the risk is: the editor has many features that react to edits, and a remote edit must look like
an edit to some of them and not to others.

- Applied on the FX thread as one multi-change (one batch), so marks, folds, LSP sync and `LineMarkTracker`
  see one batch as they do for a multi-caret edit. Incoming operations are coalesced per pulse. **Always
  through `createMultiChange`, even for a single replacement — never `replaceText`**, which moves the caret to
  the end of the edit (see the spike results below).
- A `remoteApplying` flag, read by:
  - the undo factory (kept out of undo, like a followed log's lines);
  - the outgoing capture (a remote edit is not sent back);
  - typing helpers that react to "the user typed": auto-close, `TagRenameMirror`, `TagTyping`, completion
    triggers, snippet tab stops, Vim's insert-repeat recording, the AI actions bar.
- **Your caret stays where you are.** Your caret, selection and extra carets move with the text, like a
  bookmark does: an insert before them pushes them along, an insert after them does not. The fork's
  multi-change already does this; the one fix needed is an insert exactly at a collapsed caret (below).
- **Your view does not jump.** An insert above the viewport keeps the same text on screen. Flowless already
  does this; nothing to build.
- An open completion session whose replace range a remote edit touched is closed.
- **Undo is your own.** The local undo history holds only local edits. When a remote edit arrives, the entries
  are rebased past it, by the same transform the sync uses (`collab/LocalUndo`). Nothing has to be dropped to
  keep others' text safe: the inverse of an insert deletes only the inserted characters, and a transformed
  delete steps around anything typed inside its range. An entry others have removed entirely is dropped.
  The Undo History panel and its checkpoints work as before, on the host only. The spike shows this is
  required, not a nicety: both of today's options are wrong (below).

### Spike results (phase 0, 2026-12-02)

A headless FX test (`CollabRemoteEditSpikeFxTest`, uncommitted in the worktree
`../Editora-worktrees/spike-collab-remote-edits`, branch `spike/collab-remote-edits`) opened a 407-line Java file with the caret on line 300 and the view at line 290, applied edits the
way a remote operation would arrive, and recorded the caret, selection, extra carets, top visible line and
undo. Results, with `replaceText` (what most of the editor uses) against `createMultiChange` (what the
collaboration code would use):

| Remote edit | `replaceText` | `createMultiChange` |
| --- | --- | --- |
| Insert before the caret, same line | caret jumps to the end of the insert | caret pushed along (300:8 → 300:11) ✔ |
| Insert after the caret | caret jumps to the insert | caret stays ✔ |
| Insert 2 lines far above | caret jumps to line 5 | caret 302:8 ✔, top 290 → 292 ✔ |
| Insert 2 lines far below | caret jumps to line 352 | caret stays, view stays ✔ |
| Delete 10 lines above | caret jumps to line 10 | caret 290:8 ✔, top 280 ✔ |
| Delete spanning the caret | caret to the start of the deletion ✔ | same ✔ |
| Insert inside a selection | selection lost | selection grows to include it ✔ |
| Insert at the selection's start | selection lost | selection starts after it ✔ |
| Insert before one of three carets | primary caret jumps; extras shift | every caret shifts right ✔ |
| Insert **exactly at a collapsed caret** | caret after the insert | **the inserted text becomes selected** ✘ |
| Insert 20 lines above the view, caret off screen | top 290 → 310 (same text on screen), no jump to the caret | same ✔ |
| Insert 20 lines inside the view, above the caret | view stays, caret jumps | view stays, caret 320:8 ✔ |

**Carets and view: solved by the fork as it is.** Using a multi-change for every remote edit keeps the
caret, selection, extra carets and viewport right, with one exception: an insert exactly at a collapsed
caret moves the caret but not its anchor, so the peer's text ends up selected and the next key you press
would replace it. The apply code collapses a caret that was collapsed before (after the inserted text,
like typing). It is a small fix in Editora; the fork does not need to change.

**Undo: both current options are wrong.**

- *Tracked* (a remote edit goes into the history like any edit): local `abc`, then a remote line above,
  then Undo → Undo took the **other person's** line out and left `abc`.
- *Untracked* (the followed-log flag that leaves a change out of the history): Undo applied the `abc`
  removal at its old offset, which the remote line had moved. It **deleted three spaces of someone else's
  text**, then UndoFX threw `Unexpected change received`. The followed log gets away with it because its
  lines only ever arrive at the end.

So phase 2 must rebase the local history past every remote edit. `CompletionUndoFactory`'s `RebasableQueue`
already replaces entries in place (for auto-imports). Collaboration needs it to transform every entry, not
give up after 256 changes and fall back to chronological order, as `ImportUndoRebase` does now. Phase 1
built that as pure code (`LocalUndo`) with its own fuzz test; phase 2 decides whether the editor's undo
manager delegates to it while a session is open or its queue transforms its own entries the same way.

**Cost.** On a 10 000-line Java file, a one-character remote edit costs a median 0.87 ms of FX-thread time
(p95 1.8 ms, worst 11.9 ms; headless, highlighting and settled-edit hooks included). Fifty edits in one
multi-change cost 9 ms, about 0.18 ms each. Three people typing ten characters a second is 30 operations a
second, about 3 % of the FX thread applied one by one, and much less coalesced per pulse. Coalescing is
worth doing but not urgent.

## Sessions, joining and saving

- **Start** — `Collaborate: Share Project…` on the host. It asks for a role default (viewer or editor) and
  produces an invite link, copied to the clipboard:
  `editora://collab/join?h=<host>&p=<port>&fp=<cert sha-256>&t=<token>`. The token is single-use and
  expires in ten minutes. A new invite is one command away.
- **Join** — `Collaborate: Join…` (or opening the link, through the existing single-instance IPC). The guest
  sees the host's name and certificate fingerprint before anything connects.
- **Identity (decision 5)** — a display name (default: Git `user.name`) and an SSH key. The guest picks one of
  its SSH public keys (from `~/.ssh` or the SSH agent, through the MINA SSHD layer Editora already has) and
  signs a fresh nonce from the host with it, so the host knows the guest holds that key, not just its
  fingerprint. No accounts, no server.
- **Admit** — the host gets a prompt for each guest: name, key fingerprint (`SHA256:…`, as `ssh-keygen -l`
  prints it), and whether the host has admitted that key before ("Ana — SHA256:3f…a1 — admitted 4 times" or
  "a key you have not seen"). Admit / Admit as viewer / Refuse, with "Remember this key" to admit it without
  asking next time (kept per host in the config dir, removable in Settings). Nobody gets in without the host's
  click or a key the host chose to remember.
- **What is shared** — the project's text files, minus `.gitignore`d files, `.env*`, files the secrets layer
  knows, and every encrypted file. The guest browses the host's tree in a "Shared: <project>" project and
  opens files from it; opening one asks the host for the text and starts syncing it. A guest's shared file is
  a `Path` on a `collab:` filesystem, so `Vfs.isLocal` already turns off what only works locally (run,
  terminal, Git), as it does for SFTP projects.
- **Saving** — Save on a guest sends "save" to the host, which saves with its own settings (encoding, line
  ending, format on save — the host's formatter edit then reaches everyone as an edit). Dirty state is the
  host's, broadcast.
- **The host closes a file** — guests' tabs for it become read-only, with "Save a Copy…".
- **Disconnects** — a guest's buffer turns read-only with "Reconnecting…", and its unsent edits stay
  buffered. On reconnect the guest sends them against its last acknowledged revision; the host keeps a log of
  recent revisions for that. If the guest is too far behind, it takes a fresh snapshot and its unsent edits
  are offered as a diff to re-apply, never silently dropped.
- **Ending** — the host ends the session (or quits): guests get a notice, every shared tab turns read-only with
  "Save a Copy…".

### Connecting (decision 2: both in v1)

- **Direct.** The host listens on a port it picks (setting `collab.port`, default random), over TLS with a
  self-signed certificate made at first use (BouncyCastle is already a dependency) and pinned by the invite's
  fingerprint. It works on a LAN, over a VPN or Tailscale, or through `ssh -L`. The WebSocket framing reuses
  `WebSocketServer`'s code, adding TLS and a chosen bind address.
- **Relay over SSH.** `editora --collab-relay` runs headless on any machine both people can SSH to, started
  through the existing SSH layer (`SshExecProcess`); the invite names the relay host and a session id instead of
  a port. Both editors reach it through their own SSH logins: no open ports, no NAT trouble. The relay is a dumb
  pipe: it pairs the guests' byte streams with the host's by session id and copies bytes. The host's TLS runs
  *through* it, end to end, so the relay machine sees only ciphertext and cannot pose as the host (the invite
  pins the host's certificate). The relay stops when the host's stream closes.
- One transport interface (`CollabLink` over a byte stream) under both, so the session layer does not know
  which one it runs on, and the in-memory link keeps testing everything above it.
- **Not planned:** a hosted Editora service. There is no server to run, and nobody's code passes through a
  third party.

### Safety

- Off by default; a session lasts until the host ends it or quits, and is never restored on the next launch.
- Guests run nothing on the host: no run configurations, tasks, terminal, debugger or Git in v1. A guest can
  only send edits, presence, open, list and save requests, and read-only language requests (below).
- Language requests from guests (decision 4) are an allow-list of read-only LSP methods: hover, completion
  (and its resolve), signature help, definition, declaration, type definition, implementation, references,
  document highlight, document symbols, folding ranges, semantic tokens, inlay hints. Never
  `workspace/executeCommand`, code actions, rename or formatting in v1 — they run code or write files on the
  host. Each request is rate-limited per guest, and one the host's server has not answered in 10 s is
  cancelled. A definition or reference in a file outside the share is shown read-only, as the host's text,
  and only if it is under the project or a dependency/JDK source the host's server itself returned.
- Every path a guest names is resolved inside the shared root, after links, and checked against the share
  rules; anything else is refused and logged.
- Message size and rate limits (the WebSocket server already caps messages at 16 MB and connections at 16);
  a guest that floods is disconnected.
- A guest treats the shared project as untrusted: its `.editora/` settings, tasks and language-server
  configuration are not applied.
- New network listener + remote edits to the host's files = a risk path: the PRs need `adl-reviewed`, and
  `.github/risk-paths.txt` gains the new package.

## What else it touches

| Feature | v1 behaviour |
| --- | --- |
| Language servers | Run on the host only (decision 4: full language features for guests, through the host). The host broadcasts diagnostics, so guests see squiggles and the Problems list; it answers the guests' read-only requests — hover, completion, signature help, go to definition and references, highlights, symbols, folding, semantic tokens, inlay hints — with its own server, against its own buffer. A guest's request carries its revision; its positions are carried back past the guest's unacknowledged edits to the host's revision, and the answer's ranges forward again (the same transform the sync uses). |
| Highlighting, folding, structure | Run locally on each peer from the text; nothing to sync. |
| Multi-caret, Vim mode, snippets | Their edits are ordinary batches. Vim registers, marks and the `.` repeat stay per person. |
| Bookmarks, breakpoints, notes | Per person, and they follow remote edits like any other. |
| Review threads | Per person in v1; sharing them live is a later phase. |
| Split views, narrowing | Local; a remote edit outside a narrowed range shows as usual when you widen. |
| Local History, crash recovery | Host only. A guest's buffer is not a file on its disk; on a crash it keeps a recovery copy marked "from a shared session" to offer as Save a Copy. |
| Large-file mode | Not shareable in v1 (no undo, no per-edit hooks there). The limit is the LSP tier (50 k lines). |
| Agents (MCP) on the host | An agent's `edit_buffer` is a local edit on the host, so it reaches everyone. Later: show the agent as its own participant with its own colour. |
| Plugins | Nothing in v1. Later, additive and guarded per [plugins survive releases](plugins.md). |

## Performance

The rule is that no change makes Editora slower, and with no session open collaboration costs nothing: no
listener is installed until a buffer is shared.

In a session:

- Local edit: turning the batch into an operation is linear in the batch, done in the change listener; JSON
  encoding and sending happen on a virtual thread.
- Remote edit: decoding off the FX thread; applying is one multi-change per pulse, however many operations
  arrived.
- Presence is drawn on the existing overlay canvas from a small array of peer positions: no node, no
  allocation per frame.
- New perf mode `collab`: three simulated peers each typing ten characters a second into a 10 000-line Java
  file, measuring frame time and allocation on the local peer. A `PerfBudgetFxTest` case with a session open
  and idle must equal one without.

## Tests

- **Pure, the core of it** — transform and compose; a seeded fuzz test where five clients make random edits
  (inserts, deletes, multi-part batches, surrogate pairs, edits at the same position) delivered in random
  orders and delays, asserting every document ends equal to the host's. Presence positions transformed the
  same way. Undo rebase: overlap, adjacency, drop-and-older.
- **Headless FX** — two `EditorBuffer`s in one JVM joined by an in-memory transport: carets and selections
  stay put, the viewport does not jump, marks follow, undo undoes only one's own edits, completion closes,
  Vim insert-repeat is not polluted.
- **Loopback network** — a real TLS session on 127.0.0.1: invite, admit, refuse, expired token, wrong
  fingerprint, path escape, oversize message, reconnect with pending edits, reconnect too late.
- **By hand** — two machines on a LAN, then Windows ↔ macOS ↔ Linux (the Windows VM and `ssh mac`).

All of it written by the [flake checklist](testing.md#writing-tests-that-do-not-flake): no sleeps, injected
clocks, explicit delivery order in the fuzz test.

## Phases

The phases are committed in steps on one branch, `feat/live-collab`, and go to review as one pull request
when the feature works end to end (one pull request per feature). The spike stays on its own branch and is
not merged.

0. **Spike — done 2026-12-02** (see [Spike results](#spike-results-phase-0-2026-12-02)). Carets and
   viewport need no fork change; undo needs a full rebase of the local history.
1. **Sync core — done 2026-12-02.** `com.editora.collab`, toolkit-free and `@NullMarked`, about 1 300 lines:
   - `TextOp` — the operation (retain / insert / delete in UTF-16 units, one canonical form), with apply,
     compose, transform (the first argument's insert goes first at a tie), invert (reading only the deleted
     ranges), position transform, an editor batch to an operation (`fromReplacements`) and back to
     bottom-up splices for a multi-change (`toSplices`).
   - `CollabClient` — a guest's in-flight and buffered edits, the transform of host edits past them, the
     guest's selection riding on its edits, and remote selections mapped into local terms.
   - `CollabHost` — the sequencer: integrates an edit made at an older revision, keeps the document's length
     and a bounded log (not the text: the host's editor holds that), refuses an edit too old for the log
     (`StaleRevisionException` → the guest resyncs from a snapshot).
   - `Selection` — carets and selections carried through edits (a caret moves past text inserted at it; a
     selection keeps text inserted at its edges out).
   - `LocalUndo` — own-edits-only undo and redo, rebased past every remote edit.
   - `CollabMessage` / `CollabCodec` — submit, ack, edit, presence, snapshot, resync as JSON on Jackson's
     tree model; strict reading of untrusted input (types, sizes, lone surrogates, overflowing lengths).

   Tests (about 800 lines, all pure, under two seconds): unit tests of each; 3 000-seed property tests
   (both transform orders agree, compose/invert/splices agree with apply, no split surrogate pairs, positions
   agree through inserts); a simulation of a host and 2–5 guests over 400 seeds × 300 random steps (edits,
   undo, redo, caret moves, host edits, messages read in random order, every message through the codec)
   ending with every document equal to the host's; an undo fuzz where undoing everything never removes
   another person's text. Swapping the guest's tie rule makes the simulation fail on its first seed.
2. **In the editor, one process — done 2026-12-02.** About 1 600 lines, 660 of tests.
   - Session layer, still toolkit-free (`com.editora.collab`): `HostEndpoint` (guests' links, ordering,
     forwarding, carets, a protocol-breaking guest disconnected, a stale one re-sent the document),
     `GuestEndpoint` (snapshot first, then edits; out of step → asks for the document again), `CollabLink` and
     `InMemoryLink` (two editors in one process, frames still through the codec), `DocumentPort` (what an
     endpoint needs from an editor), a `Gone` message for someone leaving.
   - In the buffer (`com.editora.editor.collab`): `BufferCollab` turns each local change batch into one
     operation and applies remote ones as one multi-change, collapsing a caret an insert landed on;
     `CollabUndoManager` is the area's undo manager for the session (own edits only, via `LocalUndo`); its
     `isPerformingAction()` is true while a remote edit is applied, so tag mirroring, auto-close, snippet
     fields and completion leave a remote edit alone exactly as they leave an undo alone — no echoed edits.
     `PresenceOverlay` draws other people's selections, carets, name flags (3 s after they last did
     something), a fading wash over text they just typed (one wash per run of typing), and a tick at the
     right edge for the line each one is on. Colours are the theme's six categorical `lane` hues
     (`ThemeProbes`), not fixed ones (ICON-08), and never a state's red, amber or green (ICON-18).
   - `EditorBuffer` gained `onDispose`, `attachPresenceOverlay`/`detachOverlay` (new `OverlayLayer.PRESENCE`)
     and `useUndoManager`/`restoreUndoHistory`. While a session lasts, `BufferUndo.applyUndoMode` keeps the
     session's history: anything that re-applied the undo mode mid-session (leaving read-only, a mode
     toggle) used to put the editor's own history back. Found by the FX test, which now pins it.
   - `Collaborate: Mirror into New Window` (`collab.mirrorToNewWindow`, eight catalogs): shares the active
     buffer and opens a guest copy in a new window. Encrypted, large-file, narrowed, filtered and read-only
     buffers are refused with the reason.
   - Tests: `EndpointsTest` (join, both-way edits, carets, late joiner, leaving, host stop, garbage from a
     guest, a guest behind the log, 300 random sessions with three guests ending in step);
     `CollabBuffersFxTest` (two real buffers: same text, caret and selection kept through a remote edit, no
     selection from an insert at the caret, own-only Undo/Redo, remote edits flagged as not typed, the
     session history surviving an undo-mode reset, carets and washes reaching the overlay, closing the
     host's tab ending the guest's session, the mirror command end to end in two windows). Guard tests,
     `CommandSweepFxTest`, the undo suites, `PerfBudgetFxTest` and `KeystrokeCostFxTest` pass.
   - **Phase 2's gaps, fixed 2026-12-02** (same branch):
     - Completion stays open while someone else types on a later line (it used to close on every remote
       keystroke, as for an undo). An edit on the caret's line or above still closes it: the list's line and
       column would no longer hold. `editor.undo.RemoteEdits` tells a remote edit from an undo;
       `CompletionSession.carriedPast` keeps the open list matching. `CollabCompletionFxTest`, with a fake
       language server: fails without the change.
     - Extra carets: checked, not a bug. The fork's extra carets move whole past text inserted at them; only the
       primary needed the fix. `CollabCaretsFxTest` pins it.
     - A split's second view shows the others too: `PresenceOverlay` is a `SecondaryPane.Followed` (and a
       `TabSurface`, so a background tab releases its canvas); `SecondaryPane.unfollow` takes the twin away with
       the session.
     - Line attribution: a 3 px bar in the author's colour beside each line someone else changed this session
       (at the left edge of the editor, by the line numbers), kept through every edit, at most 2 000 stretches.
       The minimap marks each other person's line across its column (`Minimap.setPeerMarks`). The overlay is
       mouse-transparent, so there is no hover with the name and time yet.
     - Narrowing a shared buffer ends the session without sending the others a deletion of everything outside
       the narrowed part — tested now, and the test fails without the guard.
     - The mirror's window is transient (`WindowManager.newTransientWindow`, as a file-manager launch's): never
       restored, no session file. A guest's copy is a *session copy*: never unsaved while the session lasts (no
       tab marker, no save prompt, no crash-recovery copy); when the session ends the text is the guest's own
       and unsaved.
     - A guest reloaded from the host with edits the host had not acknowledged is handed them back
       (`DocumentPort.unsentEditsLost`); the mirror opens a diff of the shared document against the copy as it
       was. Read-only diff for now: the user copies back what they want.
     - Typing cost, measured. `perf-ab.sh` cannot compare a session against a build without one, so
       `CollabTypingCostProbeTest` (opt-in, `-Dgroups=probe`) measures with and without a session in one process,
       on a 10 000-line Java file, FX-thread time of a typed key (the guest is an endpoint over a string, as if on
       another machine; the host's handling of its acks is counted):

       | | median | p95 |
       |---|---:|---:|
       | a key, no session | 1.12 ms | 1.96 ms |
       | a key, shared with one guest | 1.24 ms | 1.96 ms |
       | a remote key applied to the shared buffer | 0.47 ms | 0.78 ms |

       About 0.12 ms a key for the session (the batch made into an operation, its inverse recorded, the JSON
       written, the ack read). With no session, `PERF_MODES="typing:2000 bare:2000" scripts/perf-ab.sh
       origin/master 3` found nothing worse (typing `fx_ms_per_key` 7.34 → 7.56, +3 % within a 306 % spread;
       allocation per key −1 %); the run started on a loaded machine (load 35), so the spreads are wide.
   - Still to do before the pull request: the user guide page and the changelog entry.
3. **Over the network** — reshaped by decisions 2–5 (2026-12-03). Still one branch and one pull request;
   these are the steps it is built and committed in, each usable on its own through the mirror and tests:
   - **3a. Network, identity, one file — done 2026-12-03.** About 2 500 lines, 930 of tests.
     - *Transport:* length-prefixed JSON frames over TLS 1.3 (`collab/Frames`, `collab/net/StreamLink`), not
       WebSocket: no browser ever connects, and the relay (3d) needs a plain byte stream. A link reads and
       writes on virtual threads, delivers on the FX thread, never blocks the sender (a peer that stops reading
       with 64 MB queued is dropped), sends a heartbeat every 10 s and drops a connection silent for 35 s, and
       on close lets queued frames out first (the host's "session ended" must arrive).
     - *The host's certificate* (`collab/net/TlsIdentity`): a P-256 key and a self-signed X.509 certificate
       made in memory per session — DER written by hand, ~60 lines, because the JDK has no public builder and
       BouncyCastle's is in a jar Editora does not ship; the JDK parses it and checks its signature. Never on
       disk. Guests trust exactly the certificate whose SHA-256 the invitation names (constant-time compare).
     - *Handshake* (`collab/Handshake`, `collab/net/CollabServer`, `CollabConnector`): hello (protocol, name,
       OpenSSH public key, token or resume secret) → challenge (32 random bytes) → proof (the SSH key's
       signature over a length-prefixed domain label, nonce, certificate fingerprint, name and key) → the
       host's decision → welcome (peer id, role, document, resume secret) or a refusal with a reason. At most 8
       handshakes at once, 16 KB per handshake frame, 15 s per step, 3 minutes for the host to decide.
     - *SSH keys* (`vfs/SshIdentities`, a public face for what the SSH login layer already had): keys from the
       agent first, then `~/.ssh/id_ed25519`, `id_ecdsa`, `id_rsa`; a key file asks its passphrase only when it
       signs. Only Ed25519, ECDSA and RSA with SHA-2 are accepted; fingerprints as `ssh-keygen -l` prints them.
     - *Invitations* (`collab/Invite`, `InviteBook`): `editora://collab/join?h=…&p=…&fp=…&t=…&n=…`, read
       strictly; tokens of 128 bits, good once, for 10 minutes, spent even when refused.
     - *Sessions* (`collab/net/HostSession`, `GuestSession`): the host's participants with unique names
       ("Ana (2)"), roles and resume secrets; a guest that drops comes back with its secret and the same key,
       is let straight back in under the same name, and reconnects after 1, 2, 4, 8, then every 15 s, for up
       to 2 minutes.
     - *Reconnecting without double edits:* each guest edit is numbered (`Submit.seq`); the host logs each
       edit's origin; a rejoining guest says which revision it has, is sent nothing live until the host has
       replayed what it missed (an ack for each of its own edits the host has, the others' edits), then sends
       again whatever is still unacknowledged — an edit the host already has is recognised by its number and
       dropped. A guest without a document asks for one. `CollabMessage` gained `Rejoin`, `Resumed`, `Ended`
       (the host stopping, which ends a guest; a dropped connection does not).
     - *In the window* (`ui/CollabCoordinator`): **Collaborate: Share** (shares the active file and copies an
       invitation), **Join** (a link, a name and one of the person's SSH keys), **Copy Invitation**, **Stop**;
       the Admit prompt (name, key fingerprint, whether the key was let in before, "Let in / Let in to watch /
       Refuse", "Let this key in without asking next time"); a viewer's copy in View mode with the reason; the
       status bar item ("Shared · 2", "Joined", "Reconnecting…"; the host's is a button for another
       invitation). Remembered keys in a new store, `collab-keys.json` (`CollabKeyStore`,
       `ConfigSchema.COLLAB_KEYS` v1, shape pinned). All eight catalogs.
     - *Risk review:* `.github/risk-paths.txt` has a new group for the collaboration packages, the coordinator
       and the key store; `vfs/SshIdentities` and `vfs/AgentConnection` were already under remote logins.
     - *Tests:* `NetworkSessionTest` (real TLS on loopback: join and edit both ways, unique names, the host's
       refusal, a spent and a forged token, a proof by another key, a host with another certificate, a viewer's
       edit dropping it, a dropped connection coming back with edits from both sides, a resume secret needing
       the same key, stopping ending every guest, garbage instead of a hello); `TlsIdentityTest`;
       `SshIdentitiesTest` (Ed25519, ECDSA and RSA key files in OpenSSH format, one encrypted; SHA-1 and
       malformed input refused); `HandshakeAndInviteTest`; in `EndpointsTest` an edit whose ack was lost
       applied once, an edit lost before arriving sent again, and 300 random sessions with connections dropping
       and resuming at any point, ending in step with no fallback to a reload and nothing lost;
       `CollabNetworkFxTest` (Share and Join through a window over TLS with a real SSH key, edits both ways, the
       status item, Stop; the real Admit prompt, and a remembered key let in again without it).
     - *Not in 3a:* the settings page (bind address and invitation address are `-Deditora.collab.bind` /
       `-Deditora.collab.address` until 3e; the address is otherwise the first site-local IPv4); opening an
       `editora://` link from the browser (paste it into Join until 3e registers the scheme); key files other
       than the default three; managing remembered keys in Settings; removing a guest from the UI (the
       Participants panel is 3b). Bugs the tests found and fixed on the way: a rejoining guest was sent live
       edits before its replay and then the same edits again in it; a guest that dropped before its first
       document waited for one forever; closing a link threw away the "session ended" still queued.
   - **3b. The whole project — done 2026-12-03.** About 2 250 lines of code, 840 of new tests.
     - *One connection, many documents* (`collab/LinkMux`): each document a guest has open gets a channel of its
       own over the guest's one connection — a `CollabLink` that the document's `HostEndpoint` or
       `GuestEndpoint` runs on unchanged. A frame is routed by its type and document id
       (`CollabCodec.route`, a streaming read of two fields: about 0.4 µs against 1 µs for a full decode).
       Closing a channel tells the other side (`Part`); the connection closing closes them all. A document id is
       the path under the shared root, checked name by name on arrival (no `..`, `.`, empty names, backslashes,
       leading `/`).
     - *The session's messages* (`collab/SessionMessage`): list a folder / its listing, a folder changed, open /
       refused (not shared, missing, cannot be shared, closed, viewer, save failed), save, the host's unsaved
       state, a guest's focus (the file in front), everyone and where they are, bye.
     - *Host and guest* (`collab/HostShare`, `collab/GuestShare`): the host keeps an endpoint per open document
       and answers through its editor (`HostShare.Files`: list, open, save); two guests asking for a file while
       the host opens it both get it, opened once. A guest coming back after a drop asks again for each document
       on a fresh channel (`Rejoin`, or `Resync` for one it had no text for yet) and is taken back if the host
       still shares it, or told it is closed. A guest that breaks the protocol in one document loses its whole
       connection (`HostEndpoint.onMisbehaving`), not just that channel. One shared file is a project of one: the
       welcome says which (`Handshake.Welcome.project`), and the guest opens that file at once.
     - *What is shared* (`ui/CollabShareRules`): every file and folder under the root except what Git ignores
       (the project's `.gitignore` files, nested ones too, and `node_modules`), `.git`/`.hg`/`.svn`/`.ssh`/
       `.gnupg`, `.env` and `.env.*`, key/credential/state files and encrypted files (the Live Preview server's
       rule, now public as `LivePreviewServer.isSecretName`), and links — never listed, and a path that a link
       takes outside the root is refused. Checked again on disk (real path under the real root) for every open.
     - *In the window*: **Collaborate: Share Project** (`ui/CollabHosting`): a guest's open opens the file on the
       host as a background tab and shares its buffer; Save from a guest is the host's own Save (encoding, line
       ending, format on save); the host's unsaved state goes to guests, whose tab shows it; the host closing the
       tab ends the guests' copies of that file only (they become the guest's own text); folders guests have
       listed are watched (create/delete, debounced 300 ms) and guests re-list them. **Joining** (`ui/CollabJoined`)
       a project opens the **Collaboration** tool window (`ui/CollabPanel`, `tool.collaboration`; available only
       while the window shares or has joined): each session with its people — colour dot, name, role, the file
       they are in — **Follow** (opens the followed person's file and keeps their caret in view; typing or
       clicking in the window stops it), **Remove** for the host (the guest's resume secret stops working),
       Copy Invitation / Stop Sharing / Leave, and a joined project's folders as the host lists them (lazy, Enter
       or double-click opens, right-click Open/Refresh) with a dot on each file someone is in. Shared tabs carry
       a dot per other person in that file. Copies are named by the file, with the language from its name.
     - *Departures from the sketch above*: the guest's files are not a `collab:` filesystem: a copy is a
       pathless session copy (the editor already turns off what needs a local path for those), and the shared
       tree lives in the tool window rather than as a "Shared: <project>" project. Only a local project can be
       shared (an SFTP project is refused: share it from that machine). The host's own Project tree has no dots
       (the tabs and the tool window show where everyone is).
     - *Tests:* `ShareTest` (16: two files over one connection, two guests opening a file at once, a refusal,
       listings and change notices, save and the unsaved state, a viewer's save refused, a file opened dirty, the
       host closing one file, a guest closing and reopening, who is where, a guest coming back to every file with
       nothing lost, a file closed while away refused on return, stop, a guest sending a host's message, routing
       and a frame that cannot be routed, every session message round-tripping and paths leaving the root
       refused, and 200 random sessions over three files with opens, closes, drops and returns ending in step);
       `CollabShareRulesTest` (ignored, nested `.gitignore`, secrets, `.git`, links out of the root);
       `CollabProjectFxTest` (Share Project and Join over TLS in a window: the listing without `.env` or ignored
       files, open, edit, the host's unsaved marker on the guest's tab, Save through the host to disk, refusals,
       the host closing a file, Follow, the tool window and the tab dots). The 3a tests moved onto the share.
     - *Bugs the tests found on the way:* a guest's copy was put in front before it was known as a copy, so its
       focus never went out; the host's tab got no dot when the guest's focus arrived before the host had opened
       the file; a stream reader handing a frame to an owner thread already shut down threw.

   - **3c. Language features for guests — done 2026-12-03.** About 1 700 lines of code, 1 100 of new tests.
     - *Questions and answers on the document's channel* (`CollabMessage.Ask`, `Answer`, `Language`): a guest asks
       the host's server (`what`: a feature, plus resolving a completion item and reading a library's text) at
       offsets of the shared document, with the rest as JSON. **A question waits until the host has every edit
       the guest made** (`GuestEndpoint.ask`; its positions move with the edits made meanwhile), so its offsets
       mean the same on the host's document at the revision it names, and the host carries them past newer edits
       (`CollabHost.position`). The host answers on its document as it is when the server replies, and that
       answer arrives after every edit up to that revision — so on arrival the guest is at exactly that
       revision, and carrying the answer's positions needs no history: only the guest's own unacknowledged edits
       (`CollabClient.toLocal`). Pure, and fuzz-tested (300 seeds, every character unique, each answer checked
       to land before the character it was asked about). A host's own fault answers with nothing and never
       disconnects the guest; at most 32 questions per guest wait at once; a server that does not answer within
       20 s answers with nothing.
     - *What the host's server says about a document* (`Language`, sent with the document, after a rejoin's
       replay, and whenever its problems or what it answers change): the features the host's server answers
       there, its trigger characters and its problems, with offsets.
     - *The guest's editor asks as for its own file* (`lsp/RemoteDocument`): a guest's copy is served under a
       made-up path (`LspManager.serveRemotely`, `LspCoordinator.serveCollabCopy`), and `LspManager` hands the
       read-only questions about that path to the remote document — hover, completion and resolve, signature
       help, definition/declaration/type definition/implementation, references, highlights, symbols, folding,
       semantic tokens, inlay hints, the problems — and answers everything else as for a file no server holds,
       so formatting, code actions and rename stay off for guests. The completion items are the server's own
       (lsp4j JSON with each position an offset, the server's `data` untouched), mapped on the guest exactly as
       a local server's are (`LspAssists.completionItems` is the shared half).
     - *Targets*: one in the same file lands there; one in another shared file opens the guest's copy of it at
       that line (`MainController.openAndGoto` hands made-up paths to the session); one outside the shared files
       is sent as text, read-only, only if it is a library's — under `node_modules`, `.m2`, `.gradle`,
       `site-packages` and the like, or the JDK, or ignored under the project — never under `.ssh`, `.gnupg`,
       `.git`, `.aws`, `.kube`, `.docker`, never a `.env` or a secret by name, never a link, at most 4 MB, and
       only a file the host's server itself pointed the guest at (`CollabLanguage.Libraries`). jdtls's
       `jdt://` class files come through the host's jdtls. A library tab takes its language from its name.
     - *Bugs the tests found on the way:* a file a guest opened was a background tab on the host, whose server
       sync waits for the tab to be shown, so guests got nothing until the host clicked it (now synced at once,
       `LspCoordinator.syncShared`); a definition in an ignored file counted as shared because only names were
       checked (now `CollabShareRules.sharedIdOf`, off the FX thread).
     - *Departures from the sketch above:* no position history on the guest (see above); files outside the
       share are libraries only, not any file; inlay hints arrive without their go-to target.
     - *Tests:* `LanguageQuestionsTest` (a question waiting for the guest's edit and its answer carried past a
       newer one, a dropped connection answering with nothing, the state with the document and after a rejoin,
       the per-guest limit, positions that do not fit, the messages round-tripping and malformed ones refused,
       and the fuzz); `CollabLanguageTest` (offsets out and back, `data` left alone, which libraries a guest
       reads); `CollabLanguageFxTest` (a window sharing and joining over TLS with a scripted server: hover,
       completion with its range, a problem at the right place, nothing that changes files offered, definition
       into another shared file opening there, into a library's text, and never into `~/.ssh`).
   - **3d. Through an SSH host — done 2026-12-03.** About 550 lines of code, 330 of new tests.
     - *No relay program after all:* SSH's own port forwarding does the pairing. The host's login to the SSH
       host asks it to forward a port on its loopback interface back to the session (`ExecTarget.forwardFromTarget`,
       MINA's remote forward), and the session then listens on this machine's loopback only. Each guest's own login
       forwards a port of its machine to that one (the existing `forwardLocal`). The session's TLS runs through
       both, pinned by the invitation as before, so the SSH host sees ciphertext only and cannot stand in for the
       host. Nothing is installed on the SSH host, which needs only to allow TCP forwarding (OpenSSH's default)
       and SFTP; anyone else logged in there could connect to the port, and meets the same handshake, key proof
       and Admit prompt as on a LAN. `editora --collab-relay` would have needed Editora on that machine, a protocol
       of its own and a process per stream, for the same result.
     - *The invitation's relay form* (`Invite.relay`, `&r=host[:port]`): `h`/`p` are then where the session is
       reached on the SSH host (`127.0.0.1` and the forwarded port). The SSH host is the configured host name,
       not the host's own alias for it; the guest logs in with its own user and `~/.ssh/config`. Checked strictly
       (no leading `-`, no spaces, a port in range).
     - *Reconnecting:* the host checks its SSH connection every 5 s and, if it dropped, logs in again and asks for
       the same port, so invitations already sent keep working; a guest's way in (`GuestSession.Route`) is dialled
       again for every attempt, logging in and forwarding again when its SSH connection dropped.
     - *Port forwarding without running commands:* `ExecTargets.forwardingFor` hands out forwarding alone, so it is
       not gated on running commands on remote hosts being allowed (it runs nothing). The SSH client now lets a
       server open a connection back to this machine only for a forward it asked for, and only to loopback
       (`SshClients.forwardedBack`); agent and X11 forwarding stay refused.
     - *In the window:* **Collaborate: Share Project Through SSH Host…** asks for `[user@]host[:port]` (a
       `~/.ssh/config` Host works), logs in as the window's remote connections do (host-key question, password,
       2FA), and copies the invitation; joining one works as any other.
     - *Tests:* `CollabRelayFxTest` against the in-repo SSH server (a guest joins through it and edits with the
       host; the session listens on loopback only; the SSH connection drops, the host forwards the same port again
       and the guest comes back through a new forward); the invitation's relay form round-tripping and malformed
       ones refused; the client's forwarding rule.
     - *Found on the way:* forwarding went through the command runner, which is off unless running commands
       elsewhere is allowed; MINA's client refused every forwarded connection by default; and one JVM keeps a
       single SFTP connection per host, port and user, so the test's guest logs in as another user.
   - **3e. Finishing — done 2026-12-03.**
     - *Rebased on master* (schema 200 → 201 for the new settings, after master's notebook preview took 200): message-catalog conflicts only, plus one line in
       `EditorTabListeners` (coverage's and collaboration's calls both kept). Master's new guard against discarded
       waits found `CollabCompletionFxTest` ending on a `holdsWithin` whose answer was ignored — the test checked
       nothing; it now waits with `until`.
     - *Settings → Collaboration* (`ui/SettingsCollabPage`, beta): your name (blank: the author name), the SSH key Join
       selects first, the port and the address a shared session listens on, the address invitations give, how long
       name flags and the wash stay up (`PresenceOverlay.setTimings`). `-Deditora.collab.bind` and
       `-Deditora.collab.address` still override the two addresses.
     - *Docs*: the user guide page (`user-docs/guide/live-collaboration.md`), `docs/subsystems/collaboration.md`,
       [ADR 0020](decisions/0020-live-collaboration.md), the changelog entry.
     - *The perf probe over the network* (`CollabTypingCostProbeTest#typingCostOverTheNetwork`, `-Dgroups=probe`): a
       host's key with a guest joined over TLS on loopback, and a guest's key's trip into the host's buffer.
       First run (2026-12-03, a shared machine at load 40 on 24 cores, so every number is inflated; the comparison
       is what counts): a key in a 10,000-line buffer, median 10.4 ms with no session, 10.3 ms shared with a guest
       in one process, 8.2 ms with a guest over TLS; a guest's key reached the host's buffer in 20 ms median over
       loopback (both ends on one FX thread here). Sharing adds nothing measurable to the host's typing.
     - *Two real machines* (2026-12-04, this Linux machine and a MacBook Pro on the same Wi-Fi, a probe of the
       network layer with no window — TLS, the handshake with a key proof, a shared document, random edits both ways):
       - Direct: the guest on the Mac joined in 497 ms (TCP, TLS, key proof, admission); an edit until the host's ack
         took 4.3 ms median (p95 6.9, max 18.7); 40 s of concurrent random edits (989 by the host, 985 by the guest)
         ended in the same text on both machines (same SHA-256).
       - Through an SSH host, the Mac's own OpenSSH: host and guest each logged in with Editora's SSH layer (the
         `mac` entry of `~/.ssh/config`, its key), the host forwarded the Mac's port back to its session on loopback,
         the guest forwarded a local port to it; joined in 697 ms, a round trip 16 ms median (p95 37: each edit
         crosses the Wi-Fi to the Mac and back twice), 30 s of concurrent edits (738 and 844) ended identical.
       - Found on the way, not Live Collab's: Editora's SSH layer looks a host up in `known_hosts` by the case
         `~/.ssh/config` gives (`HostName Adrians-MacBook-Pro.local`), where OpenSSH lowercases it, so a host
         OpenSSH trusts is asked about as unknown.
     - All eight catalogs were filled phase by phase; the translations need a native speaker's review, like every
       other string.
4. **After v1** — rename, code actions and formatting from guests (they write files: they need their own
   review), shared review threads, the MCP agent as a participant, viewers with a "raise hand" to ask for edit,
   hover on the attribution bars.

Rough size: phase 1 came to about 2 100 lines with tests, phase 2 with its gaps to about 3 300. Phase 3 as
decided is roughly 7 000–9 000 more: 3a about 2 500, 3b 2 000, 3c 2 000, 3d 800, 3e 800. The finished pull
request will be far past the 2 000-line review threshold and on risk paths either way.

## Decisions

Taken by adl on 2026-12-03 unless noted.

1. **Topology** — host plus guests with operational transformation. Taken as recommended when phases 1–2
   were built on it (not asked separately); a CRDT would mean redoing the sync core.
2. **v1 connection** — **both** the direct TLS connection with an invite link and the SSH relay, in v1.
3. **What a session shares** — **the whole project**, minus ignored and secret files; guests browse it.
4. **Guest language features in v1** — **full language features through the host** (the read-only
   allow-list above; diagnostics broadcast). Writing requests (rename, code actions, formatting) stay in
   phase 4.
5. **Identity** — **a display name plus an SSH key**: the guest proves it holds the key; the host sees the
   fingerprint, admits, and may remember the key.
6. **Agents as participants** — **yes** (adl, 2026-12-04): AI agents can join a session as participants. Not in
   the first pull request (#2001), at adl's word ("In this PR"): an MCP client's edits (`edit_buffer`,
   `replace_whole_buffer`, accepted proposals) and the Agent panel's ACP writes are a participant of their own, named
   "<client> · <owner>" by the host, with their own colour, caret and tool-window row; see
   `docs/subsystems/collaboration.md`. Tests: `AgentsTest`, `CollabAgentsFxTest`.
7. **Name of the feature** — **Live Collab** (adl, 2026-12-04). The commands are **Live Collab: …**, the tool window
   and the Settings page are **Live Collab**, in every language (a name, not translated); the guide's page keeps
   its address, `/docs/live-collaboration`.
