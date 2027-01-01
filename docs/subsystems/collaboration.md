# Live Collab (live collaboration)

How several people edit the same files at once, each in their own Editora. Live Collab is **beta**. Back to
[the docs index](../README.md). Users' side: [Live Collab](../../user-docs/guide/live-collaboration.md). Why it
is built this way: [ADR 0020](../decisions/0020-live-collaboration.md). How it was built, phase by phase, with every
departure and the bugs the tests found: [the plan](../live-collaboration-plan-2026-12-02.md).

## The layers

From the bottom up; each one is tested without the ones above it.

1. **The sync core** — [`collab/`](../../src/main/java/com/editora/collab), no JavaFX:
   - `TextOp`: an edit as retain / insert / delete, with `transform`, `compose`, `invert` and `transformPosition`.
   - `CollabHost` orders every edit (a revision counter and a bounded log of past edits, no text);
     `CollabClient` is a guest's half (`ot.js`: one edit in flight, the rest buffered, the host's edits transformed
     past both). `Selection` carries carets through edits; `LocalUndo` is one's own undo, rebased past the others'.
2. **One document over a link** — `HostEndpoint` and `GuestEndpoint` speak `CollabMessage`s (`CollabCodec`, a strict
   Jackson tree) over a `CollabLink`; `DocumentPort` is the editor as they see it. Edits are numbered per guest, so a
   reconnect's replay never applies one twice; a guest too far behind the log gets a fresh snapshot. Inserts and
   snapshots never hold `\r` (`CollabCodec` refuses them: the text area would turn `\r\n` into `\n`), and after
   every remote edit both endpoints compare `DocumentPort.length()` with the edit's target length: on the host a
   mismatch restarts the revision (`CollabHost.restart`) and snapshots every guest; a guest asks for a resync. The language
   messages (`Ask`, `Answer`, `Language`) travel here too: see *Language features*.
3. **A project over one connection** — `LinkMux` splits a guest's connection into a channel per open document
   (routed by `CollabCodec.route`, a streaming read of two fields); `HostShare` / `GuestShare` speak
   `SessionMessage`s: list a folder, open, refused, save, the host's unsaved state, focus, who is where, bye. A guest
   that breaks the protocol in one document loses its whole connection (`HostEndpoint.onMisbehaving`). Per guest,
   `HostShare` allows `MAX_DOCS_PER_GUEST` documents open and `MAX_PENDING_PER_GUEST` listings and opens in the
   host's hands; more are refused (`REFUSED_LIMIT`). A folder is watched only once its listing succeeded. When the last
   guest parts from a document, `Files.unused` lets the host close a background tab it opened only for guests.
   A message too large for a frame (`Frames.fits`) is never sent: `HostEndpoint` sends that guest `Ended` for the
   document instead, which would otherwise close the connection and be sent again on every reconnect. A guest's own
   edit too large to send (`GuestEndpoint.submit`) resyncs its copy, and the edit comes back through `unsentEditsLost`.
4. **The network** — [`collab/net/`](../../src/main/java/com/editora/collab/net): framed JSON (`Frames`, 4-byte
   length) over TLS 1.3 (`TlsIdentity`: a certificate made for the session, held in memory, pinned by the
   invitation's SHA-256). `CollabServer` runs the `Handshake` (hello, a 32-byte challenge, the guest's SSH-key
   signature over it and the certificate's fingerprint, then the host's Admit) and hands an admitted guest a
   `StreamLink`. Up to the proof the whole handshake has `HANDSHAKE_DEADLINE_MILLIS` (30 s; a timer closes the
   socket), besides 15 s a read; past `ADMIT_TIMEOUT_MILLIS` the Admit question's future is cancelled on the owner
   thread, which closes the prompt and lets no late answer in. `HostSession.cleanName` cleans a guest's name as
   `AgentNames.clean` does an agent's; `HostSession` is the host's door and its `InviteBook` (single-use tokens, ten minutes);
   `CollabConnector` / `GuestSession` are the guest's way in and back (1, 2, 4, 8, then every 15 s, for two
   minutes, with the resume secret). SSH keys reach this layer only as `KeySigner` / `KeyVerifier`
   (`vfs/SshIdentities` provides them, agent or key file).
5. **The editor** — [`editor/collab/`](../../src/main/java/com/editora/editor/collab): `BufferCollab` joins an
   `EditorBuffer` to an endpoint (remote edits through one `createMultiChange`, so carets and the viewport stay put),
   `CollabUndoManager`, `PresenceOverlay` (the others' carets, selections, name flags and the fading wash on what they
   just typed, in the theme's `lane` colours), attribution bars in the gutter and marks on the minimap.
6. **The window** — `ui/CollabCoordinator` (the commands, Admit, the status-bar item, Follow), `ui/CollabHosting`
   (a shared project or file: opening guests' files as background tabs, saving through the window's own Save,
   watching listed folders), `ui/CollabJoined` (a joined session: the copies, reconnecting), `ui/CollabPanel` (the
   Live Collab tool window), `ui/CollabShareRules` (what of a project a guest may see), `ui/CollabLanguage`,
   `ui/CollabRelay`, `ui/CollabMirror` (Mirror into New Window, in one process).

## What a guest may see

`CollabShareRules`: every file and folder under the root, except what Git ignores (the project's `.gitignore` files,
nested ones too, and `node_modules`), `.git` / `.hg` / `.svn` / `.ssh` / `.gnupg`, `.env` and `.env.*`, key,
credential and encrypted files by name (`LivePreviewServer.isSecretName`), and links. Every open is checked again
on disk: the real path under the real root, and the real path relative to it passes the same name and ignore checks
(another letter case on APFS/NTFS, a Windows trailing dot, a link inside the project). On Windows a name ending in a
dot or a space is refused outright, and so is one Windows cannot have (`<>:"|?*`, control characters); a resolve that
throws is a refusal, so an open is always answered.

A guest's Save of a file that runs code on the host when saved (`HostShare.runsWhenSaved`: build scripts and
wrappers, `.editora/`, `.vscode/`, `.mvn/`) is refused (`REFUSED_RUNS`) and the host is told; the edits stay in the
host's unsaved copy. `idOf` is the name check alone (cheap, for tabs); `sharedIdOf` is the
full one and reads ignore files, so it runs off the FX thread.

## Language features

A guest's copy is served to the editor's language features under a made-up path
(`LspCoordinator.serveCollabCopy` → `LspManager.serveRemotely`): `lsp/RemoteDocument` answers the read-only
questions, and `LspManager` answers everything else as for a file no server holds, so rename, code actions and
formatting stay off. `ui/CollabLanguage.Guest` is that `RemoteDocument`; `CollabLanguage.Host` answers with the host's
`LspManager` on the real file.

- A question waits until the host has every edit the guest made (`GuestEndpoint.ask`), so its offsets mean the same
  on the host's document at the revision it names; the host carries them past newer edits (`CollabHost.position`).
- The host answers on its document as it is when its server replies, and that answer arrives after every edit up to
  that revision: on arrival the guest is at exactly that revision, so only its unacknowledged edits move the answer's
  positions (`CollabClient.toLocal`). No history is kept.
- Completion items are the server's own lsp4j JSON with each position an offset (its `data` untouched), mapped on the
  guest by the same `CompletionMapper` as a local server's.
- A target in another shared file opens the guest's copy there (`MainController.openAndGoto` hands made-up paths to
  the session); a library's source reaches a guest only when the host's server pointed it there, from dependency or
  toolchain folders and with a source extension, never a project file outside a dependency folder (the share hides
those), a credentials file, `~/.cache`, a secret or a link out (`CollabLanguage.Libraries`).
- A file a guest opened is a background tab on the host, whose server sync normally waits to be shown:
  `LspCoordinator.syncShared` opens it at once.

## AI agents as participants

An edit an MCP client makes (`edit_buffer`, `replace_whole_buffer`, an accepted proposal) runs inside
`BufferCollab.byAgent(buffer, clientName, …)`, and so does an Agent panel agent's ACP write to an open buffer
(`AgentCoordinator.applyToOpenBuffer`, named after the agent picked there); the buffer's batch then goes to its endpoint as the agent's
(`HostEndpoint.localEdit(op, after, agent)`, `GuestEndpoint.localEdit(…, agent)`, carried as `Submit.as`). The host
names the participant `AgentNames.of(agent, owner)` — "Claude Code · Hana" — from the name the owner was let in
under, never from what the guest sends, and cleans the agent's part (no control characters, no separator, 64
characters). Edits buffered together go as the agent's only when the agent made each of them (`CollabClient`). The
agent's caret is where its edit ended; its text is tinted in its colour on every side, its own included.
`HostShare.people()` lists agents after their owner (`Who.agentOf`); a guest's agents leave with it (and their carets
go, `Gone`). Undo is unchanged: an agent's edit is in its owner's undo history, as without a session.

## Through an SSH host

`ui/CollabRelay`: the host's login to an SSH host forwards a port on its loopback interface back to the session
(`ExecTarget.forwardFromTarget`, a remote forward), and the session listens on loopback only; each guest's login
forwards a port of its own to that one. `ExecTargets.forwardingFor` gives port forwarding without the command runner,
so it does not depend on remote execution being allowed. The SSH client lets a server open a connection back only for
a forward it asked for, to loopback (`SshClients.forwardedBack`). The host re-forwards the same port when its SSH
connection drops; a guest's `GuestSession.Route` is dialled again on every attempt.

## Settings

Settings → Live Collab: your name in sessions, the SSH key to join with, the port and address the host listens on,
the address invitations point to, and how long name flags and the wash stay up. With no address set, invitations name
the local address of the default route (a UDP socket connected to TEST-NET-1, which sends nothing), else the first
site-local IPv4 address of an interface that is no container or VM bridge (`CollabCoordinator.chooseInviteAddress`). `-Deditora.collab.bind` and
`-Deditora.collab.address` still override the two addresses (tests use them).

## Testing

- `collab/`: `TextOpTest` (properties), `CollabConvergenceTest` (a 400-seed host and guests), `LocalUndoTest`,
  `EndpointsTest` (300 seeds of random edits, carets, drops and returns), `ShareTest` (200 seeds over several files),
  `LanguageQuestionsTest` (300 seeds of questions answered after concurrent edits), `HandshakeAndInviteTest`,
  `CollabCodecTest`, `net/NetworkSessionTest` (TLS on loopback).
- `ui/`: `CollabBuffersFxTest`, `CollabCaretsFxTest`, `CollabCompletionFxTest` (one process), `CollabNetworkFxTest`, `CollabProjectFxTest`,
  `CollabLanguageFxTest` (a scripted language server), `CollabRelayFxTest` (the in-repo SSH server), and
  `CollabShareRulesTest`.
- `CollabTypingCostProbeTest` (`-Dgroups=probe`) measures what a session adds per key, in one process and over TLS.
  `perf-ab` cannot A/B a session (the probe is compiled against both builds), so it is a probe of its own.
- In one-window FX tests the window's active tab is the host's focus: open the file for real rather than setting
  it. A second login as the same user to the same SSH server takes over the first in one JVM (MINA keeps one SFTP
  connection per host, port and user), so a test's guest logs in as another user.
