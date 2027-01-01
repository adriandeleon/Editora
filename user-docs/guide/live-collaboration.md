---
title: Live Collab
description: Edit the same project with other people in real time, each in their own Editora, with their carets, names and language features — no account and no server of ours.
category: Workspace
order: 11
beta: true
---

Live Collab lets several people edit the same files at the same time, each
in their own copy of Editora on their own computer. Everyone sees the others'
carets and selections in their colour, with their name, and what they just typed
stays tinted for a moment.

One person **hosts**: their project and their files are the ones being edited,
saved on their disk. The others **join** with an invitation link and an SSH key.
There is no Editora account and no Editora server: the guests connect to the
host directly, or through an SSH host you can all log in to, and the connection
is encrypted end to end.

| Action | Command |
| --- | --- |
| Share this window's project | `collab.shareProject` |
| Share the project through an SSH host | `collab.shareProjectSsh` |
| Share the active file alone | `collab.share` |
| Copy a new invitation | `collab.copyInvite` |
| Join | `collab.join` |
| Stop sharing, or leave | `collab.stop` |
| The Live Collab tool window | `tool.collaboration` |

## Hosting

Open the project and run **Live Collab: Share Project**. Editora starts
listening and copies an invitation link to the clipboard; send it to one guest.
Each link is good for one person, once, for ten minutes: **Copy Invitation**
makes another.

When a guest arrives, Editora asks you whether to let them in: as an
**editor**, as a **viewer** who only watches, or not at all. It shows the name
they gave and their SSH key's fingerprint, and can remember the key so the same
person gets in next time without asking. A guest waits three minutes for your
answer; after that the question closes, and answering it late lets nobody in. A
name with line breaks or other control characters is cleaned, and one with the
`·` of an AI agent's name loses it, so no guest can pass for someone's agent.

The guests reach your computer at the address in the invitation: on the same
network, over a VPN or Tailscale, or through an SSH host (below). Editora picks
the local address of the network your computer reaches the internet through,
passing over container and virtual-machine bridges (`docker0`, `virbr0`,
`vboxnet0`…); Settings → Live Collab sets another, and the port.

### What guests can see

Guests browse your project's folders in the Live Collab tool window and open
files from there. They never see:

- what Git ignores (your `.gitignore` files, nested ones too, and
  `node_modules`),
- `.git`, `.env` and `.env.*` files, `.ssh` and `.gnupg` folders,
- keys, credentials and encrypted files,
- links, nor anything outside the project, under any spelling (another letter
  case on macOS and Windows reaches the same file, and is checked as the file
  on disk).

A file a guest opens opens on your side as a background tab, which closes again
when no guest has the file open any more (or you stop sharing), unless you have
looked at it or it has unsaved changes. A guest can have up to 64 files open at
once. Saving is yours:
**Save** on a guest's tab asks you to save, with your settings (encoding, line
endings, format on save), and the guest's tab shows when your copy has unsaved
changes. Closing a file's tab on your side ends the guests' copies of that file.

A guest cannot save a file that runs code on your computer when it is saved:
build scripts and wrappers (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) and the files in
`.editora/`, `.vscode/` and `.mvn/`. Editors can still change them; the edits
stay in your unsaved copy, the status bar tells you who asked, and you check
them and save yourself.

### Through an SSH host

When your guests cannot reach your computer, run **Live Collab: Share Project
Through SSH Host…** and give an SSH host that you and they can all log in to:
`host`, `user@host:port`, or a `Host` from your `~/.ssh/config`. Editora logs in
as it does for [remote files](/docs/remote) and forwards a port on that host to
your session; the invitation names the host. Each guest logs in there with their
own account.

Nothing is installed on that machine and no port is opened to the network. The
SSH host only sees encrypted traffic, and cannot pose as you: the invitation
pins your session's certificate. It needs to allow TCP forwarding, as OpenSSH
does by default. If your SSH connection drops, Editora logs in again and keeps
the same port, so invitations you already sent still work.

## Joining

Copy the invitation link, run **Live Collab: Join**, and check the link, your
name and the SSH key to prove who you are (from your SSH agent or `~/.ssh`).
Once the host lets you in, the Live Collab tool window shows the project's
files; open them from there (`Enter`, a double-click, or right-click ▸ Open).

Your tabs are copies: the files stay on the host's computer. Completion, hover,
go to definition, references, the outline, folding, semantic highlighting, inlay
hints and the problems all come from the **host's** language server, as if the
project were yours. What would change files the host has not shown you —
rename, quick fixes, formatting — is not offered to guests. Go to definition
into a library opens its source read-only: only a source file in a
dependency or toolchain folder (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), never a file your share hides nor a credentials
file such as `gradle.properties` or `settings.xml`.

If your connection drops, Editora reconnects for two minutes and takes back
every file you had open, with nothing lost.

## Who is where

The Live Collab tool window lists everyone in the session, the file each one
is in, and their role. Shared tabs, and files in a joined project's tree, carry
a dot in the colour of each person there.

- **Follow** opens the file someone is in and keeps their caret in view. Typing
  or clicking in the editor stops following.
- **Remove** (host only) disconnects a guest, who cannot reconnect without a
  new invitation; Editora asks first. A guest whose connection has dropped is
  listed as **reconnecting**, and can be removed too.
- **Stop Sharing** ends the session for everyone; **Leave** ends it for you.

## AI agents

An AI agent working through your Editora — Claude Code or another client of
[Editora's MCP server](/docs/mcp), or the Agent panel — takes part in the
session as a participant of its own. When it edits a shared file, everyone sees
its text tinted in its own colour, its caret with its name, such as
**Claude Code · Hana**, and a row for it in the Live Collab tool window that
says whose agent it is. You can follow it like anyone else.

An agent is always named after the person whose Editora it works through, so it
cannot pass for someone else. It leaves the session when that person does, and
it has no Remove button of its own: removing the person removes their agents.
A guest's agent can edit only if the guest is an editor, not a viewer.

## Settings

Settings → Live Collab:

- **Your name**: what the others see. Blank uses your author name.
- **SSH key to join with**: the key Live Collab: Join selects first.
- **Port** and **Listen on**: where your session listens when you host (`0`:
  any free port; blank: every network interface).
- **Address in invitations**: the address guests use to reach you, when it is
  not your first local one (a VPN or Tailscale address, say).
- **Name flags** and **Others' new text**: how long a name stays above someone's
  caret after they move, and how long what they typed stays tinted.

## Limits

- The session ends when the host leaves; there is no handing the host role over.
- Only a project on the host's own computer can be shared, not one opened over
  SFTP.
- A file whose text takes more than 16 MB is not shared. A shared file that
  grows past what one message can carry (32 MB, say from a huge paste on the
  host's side) ends the guests' copies of it. A guest's own paste that large is
  not shared: their copy goes back to the host's text, and a comparison opens
  with what they had, to take parts of it back in smaller pieces.
- Guests cannot start the host's builds, tests, debug sessions or terminals.
- Admitting an **editor** means trusting them with code that runs on your
  machine, as you would someone who can push to your repository: they can
  change any shared source file, and what they change runs when you build, test
  or run it. Build and run settings files need your save (above), but check
  what an editor changed before you run anything. Admit people you do not
  trust that far as viewers.
