# 0020 — Live collaboration: a host that orders every edit, operational transformation, no server of ours

**Status:** Accepted

## Context

People asked to edit the same files at the same time from their own Editoras, each seeing where the others are.
The choices that shape everything after them are the topology (who decides the order of edits), the algorithm that
keeps copies in step, how people reach each other, and what of the host's machine a guest may touch. The comparison
was with VS Code Live Share (a host, guests through Microsoft's relay, language features through the host), Zed
(CRDT buffers through Zed's servers), JetBrains Code With Me (a host, a relay or direct connection), and the CRDT
libraries (Yjs, Automerge, diamond-types). The full plan, its spike and every phase's notes are in
[live-collaboration-plan-2026-12-02.md](../live-collaboration-plan-2026-12-02.md).

## Decision

- **One host, any number of guests, the host ordering every edit; operational transformation in the `ot.js`
  shape** (`collab/TextOp`, `CollabHost`, `CollabClient`): a guest has at most one edit in flight, buffers the rest,
  and transforms the host's edits past them. Rejected: a CRDT. The host already holds the file on disk, its language
  server and its build; a CRDT would add per-character metadata and tombstones to every document for a property
  (no central order) that this arrangement does not need, and a second history to reconcile with Local History and
  undo. The host's copy is the file, so saving, formatting and the language server need no change.
- **Each person's undo is their own** (`collab/LocalUndo`), rebased past the others' edits, not one shared history.
- **No Editora server.** The host listens itself, over TLS 1.3 with a certificate made for the session and pinned by
  the invitation link, and guests prove an SSH key by signing the host's challenge; the host admits each new key
  (and may remember it). Where the two cannot reach each other, **an SSH host both can log in to** carries the
  connection by SSH's own port forwarding, with TLS end to end through it, so it sees ciphertext only. Nothing of a
  session ever passes through a third party, and there is nothing to run or pay for.
- **A guest sees the project, not the machine.** Folders are listed and files opened through the host, minus what
  Git ignores, `.git`, `.env` files, keys and credentials by name, and links leading out of the project; language
  features answer only questions that read (hover, completion, navigation, symbols, problems), never ones that write
  (rename, code actions, formatting); library sources reach a guest only when the host's own server pointed it there,
  and only from dependency or toolchain folders.
- **Positions are offsets of the shared document, carried by the same transforms as edits**, so carets, selections
  and language answers land where they were meant after concurrent edits.

## Consequences

- When the host leaves, the session ends; there is no hand-over of the host role, and a guest's copies stay as their
  own text.
- The host's machine must be reachable: on a LAN, over a VPN or Tailscale, or through an SSH host — there is no
  NAT traversal of our own.
- Everything that already works on the host's files (save, format on save, Local History, the language server, Git)
  works unchanged; guests' copies are path-less buffers, and the editor already turns off what needs a local path.
- The wire protocol is ours (framed JSON over TLS) and versioned in the handshake; a change to it must stay additive
  or bump `Handshake.PROTOCOL`.
- Writing language features for guests (rename, code actions, formatting) need their own review before they come,
  since they change files the guest cannot see.
