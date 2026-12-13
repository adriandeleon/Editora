# ADE History pane

Status: built on `feat/ade-history` (2026-12-13). The ADE window's ninth side pane, **History** (`tool.adeHistory`,
Ctrl+Alt+9, ⌘⌥9 on a Mac, `C-M-9` in Emacs), lists every prompt and every artifact of a session or of all sessions,
and takes the transcript to the prompt a row came from. With it, two transcript commands step from prompt to prompt:
**Previous Prompt** and **Next Prompt** (Ctrl+Shift+↑ / ↓, ⌘↑ / ↓ on a Mac, the same keys that jump between prompts
in the terminal).

| Prompts, All Sessions, Editora Light | The same, Editora Dark |
|---|---|
| ![Prompts of every session, light](../user-docs/screenshots/docs/ade-history.png) | ![Prompts of every session, dark](../user-docs/screenshots/docs/ade-history.dark.png) |

The shots come from `scripts/screenshots/docs11/ade-history.txt` (`java scripts/screenshots/Shoot.java
docs11/ade-history.txt`), which also shoots This Session and the Artifacts tab.

## What it lists

One pane, two tabs and two scopes, all pill toggles in the pane's head:

- **Prompts**: every prompt the user sent, newest first, with its turn, its time and whether it was sent during a
  turn, by Auto-fix, or with pictures. The whole text (up to `ChatHistory.MAX_PROMPT_CHARS`, 20,000 characters) is
  kept for the filter, Copy and Use as Draft; a row shows its first `ROW_CHARS` (280).
- **Artifacts**: what the session made or brought in, newest first:
  - **files** the agent changed or created, one row per path, with the lines added and removed over the whole
    session and how many turns touched it (from the turns' `files` notes; a tool call's diff alone makes the row
    appear before the turn ends);
  - **pictures**: attached to a prompt or returned by a tool (screenshots), one row per picture;
  - **plans** the agent proposed (the `plan` notes), named by their first line;
  - **links** in the agent's replies (`http(s)://…`, trailing punctuation trimmed), one row per address, at most
    `MAX_LINKS` (200) per session.
- **This Session** follows the session shown in the transcript; **All Sessions** reads every session the window
  knows (open, closed and archived), each row naming its session last on its second line.

A filter field narrows the list by its text (and, in All Sessions, the session's title). Down moves into the list,
Esc clears the filter.

## Going to a prompt

Selecting a row in This Session shows its prompt in the transcript at once (`AdeTranscript.jumpToPrompt`), so the
arrow keys walk the chat from prompt to prompt. In All Sessions, Enter or a double-click does it, showing the row's
session first (a closed one read-only, as `AdePastChat`). An artifact goes to the prompt of the turn it came from;
Enter on an artifact opens it instead: a file in the IDE, a picture in the picture viewer, a link in the browser, a
plan at its prompt.

`jumpToPrompt(text, at, fromEnd)` finds the prompt card by its time when the log kept one, else by its place from the
end among prompts with the same text, else by its text (`samePrompt` compares the first 500 characters of long
prompts, as a prompt's card may hold a folded copy). A session whose transcript is not built yet (a closed session
still loading) jumps once it shows (`AdePastChat.whenShown`). With no card found it falls back to the find bar on the
prompt's first words (`findPhrase`).

The row menu (right-click, Shift+F10, the Menu key) has **Show in Session**, **Open** (artifacts only, with the reason
greyed otherwise), **Use as Draft** (prompts only: puts the prompt in the composer, never sends it) and **Copy**.
**Refresh** in the head reads the logs again.

**Previous Prompt / Next Prompt** (`ade.transcript.previousPrompt`, `ade.transcript.nextPrompt`; in the card menu
after Find in Transcript, and in the command palette) move from the keyboard place (Alt+↑/↓'s cursor) when it is on a
prompt, else from the first card on screen, scroll the prompt to the top and mark it. The transcript handles the keys
itself, through `TerminalKeys.isPreviousPrompt` / `isNextPrompt`, so they are the same in every keymap.

## Reading

`ChatHistory` (package `session`) is a pure accumulator over what a transcript log replays: `TranscriptEvent`s and
`TranscriptLog.Note`s. `ChatHistoryReader` keeps one per log and reads a log incrementally from where it stopped
(64 KiB chunks, complete lines only; a shorter file starts over, a deleted one is dropped), so a refresh of All
Sessions reads only what was appended. In All Sessions it forgets logs of sessions that are gone (`retain`).

The pane reads through `AdeHistoryPane.Host`, which `AdeSessions.historyHost()` implements: the records, their titles
and logs, `flushThen` (flush every chat's pending log lines, then run on the FX thread after the writes) and the
actions. A refresh flushes, reads off the FX thread (`OffFx.then`, blocking site `AdeHistoryPane.read`), and applies
the snapshot on the FX thread if no newer refresh started. While the pane shows, a prompt, a turn's files, a plan or a
turn's end refreshes it, throttled to one read per 500 ms (`FxThrottle`).

## Cost

No hot path is touched. A hidden pane does nothing: `AdePanes` builds it the first time it shows and tells it
`follow(null)` when another pane shows, which stops listening to the transcript. The read is off the FX thread and
incremental, and the rows are a virtualized `ListView`. The transcript commands walk the flow's items only when
pressed.

## Tests

- `ChatHistoryTest`: prompts (turns, sent during a turn, Auto-fix), file rows (dedupe, counts once per turn),
  pictures, plans, links (trimming, the cap), the reader (incremental, an unterminated last line, a deleted or
  rewritten log, `retain`).
- `AdeHistoryPaneFxTest`: `jumpToPrompt` by time, place and words; `stepPrompt` and its keys; `AdePastChat.whenShown`;
  This Session listing, selection, Use as Draft and opening a link; All Sessions, the filter, Enter and opening a file;
  a live refresh and no read off screen.
- `KeymapsTest`, `AdeWindowStateTest`: the ninth pane's chord in every keymap and its place in `PANES` (an older build
  that does not know `history` opens its first pane).

## Strings

51 keys under `ade.history.*`, `command.ade.history.*`, `command.ade.transcript.{previousPrompt,nextPrompt}` and the
pane's name and command, in all 11 catalogs. The ten translations are machine-made and wait for a native speaker's
review.
