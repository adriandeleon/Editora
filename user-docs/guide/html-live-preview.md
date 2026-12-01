---
title: "HTML live preview"
description: "Open an HTML page in your browser from Editora's local server and have it reload as you type, for local, encrypted and remote files."
category: Languages
order: 10
---

Part of [HTML](/docs/html).

On an HTML file, a floating **globe** button at the top right of the editor
opens the page in a browser, served by a small web server inside Editora that
only this machine can reach. The page reloads as you edit.

- **HTML Preview: Open in Browser** (`htmlPreview.open`) opens the page in the
  browser you used last, or the one chosen in Settings.
- **HTML Preview: Open in Browser…** (`htmlPreview.openIn`) picks one of the
  detected browsers.
- The preview is **on by default**. Turn it off with **Enable HTML Live
  Preview** on the **HTML Preview** card in Settings → Web, or with *View:
  Toggle HTML Live Preview* (`view.toggleHtmlPreview`). **Open the preview in**
  on the same card chooses the browser (the system default until you choose
  one).

The globe shows on `.html`, `.htm` and `.xhtml` files and on a file that opens
as HTML from its first lines or its modeline, not on templates or
[encrypted files](#encrypted-files). A new, untitled
page must be saved once, so its stylesheets and images have a folder to load
from: *Save the HTML file first so its assets can load.*

The preview follows a file to its new name. After **Save As**, **Encrypt
File…** or a rename (from the tab menu or the Project tree, a folder moved with
the file in it included), the old address serves the file on disk, or nothing
once it is gone, and the new name serves your edits; the site reloads. After
Encrypt File… the new `.gpg` name is never served and your edits reach neither
name (see [Encrypted files](#encrypted-files)).

## What is served

The preview serves the page's whole **site**, so `../css/site.css` and
root-relative `/img/logo.png` links load. The site root is:

- for a file in the project, the project folder;
- otherwise, the folder found by climbing from the file's folder: the nearest
  folder that holds an `index.html`, then on up while the folder above holds
  one too. `site/blog/post.html` is served from `site/` when both `site/` and
  `site/blog/` have an `index.html`, and a saved page higher up, in Downloads
  or `~/src`, is not reached past a folder without one. The climb never goes
  into your home folder or above, Downloads, Desktop, Documents or a temporary
  folder;
- otherwise, the file's own folder.

[Go to Definition](/docs/html#following-links) on a `/css/…` link, the
[markup checks](/docs/html#markup-checks) and the
[HTML language server](/docs/html-language-server) start from the same folder,
and so open the file the browser loads, in these cases:

- a page in the project, unless the project is your home folder, Downloads,
  Desktop, Documents or a temporary folder: the preview then uses the rules
  for a loose file, while Ctrl-click and the server start from the project;
- a page outside the project with no `package.json` or `.git` in its folder or
  any folder above it (one in your home folder or above it does not count):
  both use the site root above.

When such a page does have a `package.json` or `.git` above it, Ctrl-click and
the server start from that folder, and the preview still serves the site root.
The two agree only when that folder is the site root; for a page in a
repository's `docs/` folder, for example, the preview serves `docs/`, while
Ctrl-click looks for `/css/site.css` at the top of the repository.

Folder addresses work as on a static host: `/` and a folder link such as
`blog/` serve that folder's `index.html`, and `blog` without the slash
redirects to `blog/`. There is no folder listing: a folder without an
`index.html`, the site root included, is not found.

Some files are never served, whatever the page asks for; they answer *not
found*:

- hidden files and folders (`.env`, `.git/`, `.ssh/`, `.npmrc`…), except
  `.well-known`;
- private keys: `*.pem`, `*.key`, and `id_rsa`-style files without an
  extension or ending in `.pub`;
- certificate and password stores (`*.p12`, `*.pfx`, `*.kdbx`), Terraform
  state and variables (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  databases (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` and
  `secrets.*`;
- [encrypted files](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

A page you preview in a hidden folder, such as `.github/` or `.vitepress/`, is
served with the files of its own folder, still without the dotfiles and
secrets in it. Nothing in `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
or a `.env…` folder is ever served.

A page sitting directly in your home folder, Downloads, Desktop or Documents
(also their OneDrive forms, under `~/OneDrive` or the folders `%OneDrive%`
names on Windows), in a temporary folder (`/tmp`, `/var/tmp`, `/dev/shm`,
macOS's `/private/tmp` and the system's own), or at the top of a drive, is
refused, because the whole folder would be served: *Not serving …: the preview
server exposes the file's whole folder. Move the HTML file into its own folder
first.* When the project is your home folder, the rules for a loose file apply
instead.

Video and audio play and seek (Safari included), because files are streamed
with byte ranges. Only HTML pages up to 20 MB and the unsaved text of open
files are put together in Editora's memory, a few at a time; everything else is
streamed from disk, text files included. If something requests such pages and
stops reading them, other pages wait at most 10 seconds for their turn and then
answer *503 Service Unavailable* instead of hanging; they load again once those
connections close. Streamed files and live reload are not held up. A file open
in [large-file mode](/docs/troubleshooting#performance), or with more than
about 4 million characters, is served from disk without its unsaved edits. Each
page keeps its own character encoding.

## Live reload

The page reloads when you edit it, when you save it, and when you edit or save
any other file of its site that is open in Editora: a stylesheet, a script,
another page. Opening a file without editing it reloads nothing. Unsaved edits
are served as you type. An edit to a stylesheet only swaps the page's own
stylesheets without a reload, so the page keeps its scroll position and state;
stylesheets from a CDN or another site are left alone. Closing a file serves
it from disk again. Files changed outside Editora, such as a build tool writing
`dist/`, are not watched.

Each previewed site has its own address, with its own port on `127.0.0.1` and
its own random path. The browser keeps sites at different addresses apart, so
a page you preview later, such as a downloaded one, cannot read another site's
files or unsaved edits. Previewing a page of a site already served reuses it.
Up to 32 sites are served at once; past that, the one served least recently
stops. Each **Open** opens a new browser tab. The tabs keep working until the
server stops: when the preview is turned off or the window closes. The address
changes every time the server starts. A tab whose server has stopped backs off
and then says *Editora's preview server has stopped. Open the preview again
from Editora.*

## Browsers

Editora detects Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera and Arc. On Linux it also finds
Flatpak and Snap installs and other web browsers by their desktop launchers: a
launcher in the `WebBrowser` category (or one that opens both web addresses and
HTML files) that is not hidden and is meant for your desktop. A launcher whose
`TryExec` program is gone is not listed, whether it names a program on your
`PATH` or a path such as an AppImage or a browser in `/opt`, so a browser you
removed drops out of the browser menu and Doctor. An app that only opens links,
such as a chat app, is not listed. On Windows it finds per-user installs too. A
browser installed later shows up without reopening the window. Doctor's **Web
Browsers** row lists what was found.

If the browser you chose is no longer installed, **Open** uses the system
default browser and says *Brave wasn't found, so the default browser opened
the preview at …*. Your choice is kept, so Settings → Web shows it as *Brave
(not found)* until you choose another or reinstall it.

## Status messages

The status bar says what happened:

- *Opening in Firefox…*, then *HTML preview at http://127.0.0.1:…*.
- *Couldn't start the preview server: …* for a server problem.
- *Couldn't open the browser: …* for a browser that could not be started.
- *Brave wasn't found, so the default browser opened the preview at …* when the
  chosen browser has gone.
- *Firefox quit right away (exit code 1). The preview is at …*, with the
  address to open by hand.

## Encrypted files

The preview never serves an [encrypted file](/docs/encrypted-files), because
every script the page runs, a CDN or analytics script included, could read
what it is given. An encrypted page has no globe, and the HTML Preview commands
say *HTML Live Preview doesn't serve encrypted files: every script the page
runs could read the decrypted text.* The decrypted text of an encrypted file
you have open never reaches the preview, and the encrypted file itself is not
found.

That holds when a file becomes encrypted while the preview runs, too. After
**Encrypt File…**, the old address no longer serves your edits: it serves the
unencrypted file still on disk, if you kept it, and nothing once it is deleted.
Text you typed before encrypting and never saved unencrypted is not served.

## Remote files

The preview serves local files only. A file on an [SFTP host](/docs/remote) has
no globe, and the HTML Preview commands say *HTML Live Preview serves local
files only; this file is on a remote host.*
