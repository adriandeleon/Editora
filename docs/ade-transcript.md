# ADE transcript

Status: built for M3 on `feat/ade`. The ADE window does not exist yet: the component is tested on its own, and M3
puts it in the window's centre column.

`com.editora.ui.AdeTranscript` is the ADE window's transcript. It is a second `TranscriptView` of a chat's
`com.editora.session.TranscriptModel` (M1a, [subsystems/ai.md](subsystems/ai.md#the-transcript-model)). The IDE's AI
Agent panel is the first one, through `AgentPanelView`. Both can show one chat at once and stay in step.

| Working, Editora Light | Working, Editora Dark |
|---|---|
| ![Working, light](images/ade-transcript/ade-transcript-working-light.png) | ![Working, dark](images/ade-transcript/ade-transcript-working-dark.png) |
| **End of turn, Editora Light** | **End of turn, Editora Dark** |
| ![Done, light](images/ade-transcript/ade-transcript-done-light.png) | ![Done, dark](images/ade-transcript/ade-transcript-done-dark.png) |
| **A plan waiting for approval, Editora Light** | **A plan waiting for approval, Editora Dark** |
| ![Plan, light](images/ade-transcript/ade-transcript-plan-light.png) | ![Plan, dark](images/ade-transcript/ade-transcript-plan-dark.png) |

`AdeTranscriptShotsFxTest` writes these shots when run with `-Deditora.test.shots=<dir>`.

## What it shows

| Model event | What the transcript shows | Cell |
|---|---|---|
| `UserPrompt` | The prompt as a rounded card, with its attached pictures as thumbnails ([Images](#images)) and the context the editor sent under it, muted. Past `Prompt.FOLD_LINES` (15) lines or `FOLD_CHARS` (2,000) characters it shows its head only, with "Show the whole prompt (N lines)" and "Fold the prompt" (`AdeFoldedText`; only the shown text is built). Its context menu has Rewind to Here; ↶ shows only on a turn the chat's rewind book knows (`setRewindable`), greyed with the reason as its tooltip while a turn runs; a rewound prompt is dashed and muted, with "↶ Rewound" on it. The model numbers each prompt by the turn it starts (`turn`); one sent during a turn (`duringTurn`, G4) takes that turn's number, says "Sent during the turn" under its text, and has no ↶. | own (`.ade-prompt`) |
| `Rewound` | Marks the prompts of the rewound turns, and adds a line: "↶ Rewound turns 2 to 4: 3 files put back." | own |
| `AgentText` | The reply as Markdown. Chunks join one entry until another entry follows or the turn ends. | `MarkdownRenderer` |
| `Thought` | One closed line: "Thinking…", then "Thought for 4 s". Opening it shows the text. | `AgentThoughtBlock` |
| `ToolCall` | One compact row per call: kind icon, title, diff badge and status glyph. An update changes the row in place. Pictures it returned show as thumbnails under the row ([Images](#images)). | `AgentToolCard` |
| `ToolLine`, `Line` | A muted line; a tool line gets the ⚙ glyph. | own |
| `Failure` | "The turn failed", the message, and Retry when the turn can be sent again. Retry works once. | own (`.agent-error`) |
| `Permission`, `PermissionSettled` of a question request | The question card ([Questions](#questions)): the agent's questions with their options, folded once answered to what was chosen. It waits on you as a permission does. | `AgentPermissionCard` with `AgentQuestionForm` |
| `Permission`, `PermissionSettled` | One line (`AdeDecisionRecord`): "! Waiting: …", then how and when it was answered. The card itself waits in the decision dock over the composer (`AdeDecisionDock`, [ade-ui-design.md](ade-ui-design.md#decision-dock), P3). The first answer from any view wins. A plan request also makes the task list's plan wait. While the user reads further up, a new card does not scroll the view: "↓ Latest" turns amber, "↓ Waiting on you". | `AdeDecisionRecord`, `AdeDecisionDock`, `AgentPermissionCard` |
| `TurnSummary`, `TurnFiles` | Nothing of its own: the turn's footer shows the files as chips, "Foo.java +3 −1", the first `AgentTurnSummary.LINKS` (8), then "+N more", with Review and Undo ([Turns](#turns)). | — (data for `.ade-turn-footer`) |
| `Plan` | The pinned task list's live plan: "Tasks · 2 of 4", a progress bar, and one row per task (☐ ◐ ☑). | `AdeTurnCards` |
| `Busy` | The ticker under the last entry: a spinner and what the agent does now, how long the turn has run and its steps ("Editing README.md · 0:07 · 3 steps"), ticked once a second while the view is attached; "Waiting on you" while a permission or a plan waits. When the turn ends, the reply and thought close, unfinished calls show stopped, the task list folds to its line, the turn's work folds to its line, and its footer ends the transcript ([Turns](#turns)). | own (`.ade-ticker`) |
| `Cleared` | Everything goes. | — |
| `Title` | Kept for the window's header (`title()`). | — |
| `ModeLabel` | Nothing shown; the task list checks whether a plan mode it waits on was left. | — |
| `AgentLabel`, `ModelLabel`, `Usage`, `ContextUse` | Nothing in the transcript: the composer follows the model itself (`AdeComposer.follow`) for its context ring and usage, and the chips show the agent and model. | — |

The root has the `agent-panel` style class as well as `ade-transcript`. The shared cells keep the panel's rules in
`app.css`, as `ade-ui-design.md` (Reusing the IDE agent cells, item 1) planned. The `.ade-*` rules after them set what
the ADE draws its own way:

- the prompt bubble;
- the tool rows: no box, just a rule on the left;
- each turn's work line and footer ([Turns](#turns));
- the task list and the recap;
- the ticker.

They use only theme roles (`-color-*`) and the state colours (`-state-accent`), so Editora Light, Editora Dark and
every other theme work.

### Replies

Replies use the same pipeline as the panel. `MarkdownRenderer.parseForRender` runs off the FX thread (the
`AdeTranscript.parse` site, PERF-01). `MarkdownRenderer.renderDocument` builds the nodes with `DATA_ONLY` images. A
streaming render colours an open code fence from where its last pass ended ([Syntax colours](#syntax-colours)).

A streaming reply renders only its tail, as the IDE panel does (ADE review 2026-12-10, T3). At most every
`AgentPanel.RENDER_INTERVAL_MILLIS`, `AgentStreamSplit.settledEnd` finds where the settled blocks end. The blocks
settled since the last render are parsed and appended once, and only the open tail is parsed again. So a long reply
is parsed about once over, not whole on every render. The open tail is one block, though: a reply that is one long
paragraph never settles and is rendered whole at each tick (about 35 MB of nodes and CSS at 51 KB). Two rules keep
that from taking the FX thread over. A render due at once is posted (`FxThrottle`'s `deferImmediate`), never run
inside the chunk that asked for it, so a chunk costs the same however long the reply (`AdeTranscriptCostFxTest`,
`chunks_25_bytes_*`). And the interval counts from the end of the render before (`ThrottlePolicy.finished`): when a
render took longer than the interval, the old start-stamped interval made every next chunk run one at once, back to
back, inside the agent's events. When the turn ends, the reply renders once more: only its tail,
unless `AgentStreamSplit.needsWholeRender` says the split would show it wrong (a reference-style link, a footnote),
and then whole, off the FX thread. A reply keeps `AgentPanel.MAX_ENTRY_CHARS` characters and notes how many were cut.
A long reply rebuilt after its node was let go shows a plain preview of its first `PREVIEW_CHARS` (4,000) characters
until its render lands (T14). Diagram surfaces are numbered across every transcript, so two transcripts never share
one (T6).

The panel also wires inline-code paths and code-block actions (Insert, New Tab). That code is private in
`AgentPanel` too. The ADE gets it when that code moves to a shared `Transcript` piece (`ade-ui-design.md`, item 4).

### Images

ADE vs Claude Code Desktop gap G5 ([ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md)). A picture in a
transcript is a `com.editora.agent.TranscriptImage`: a reference to its bytes (in memory, a file, or not kept), its
name, type, content hash, size and dimensions read from its header (`ImageHeader`: PNG, GIF, JPEG, BMP, WebP), never
a decoded picture.

**Where pictures come from.**

| Source | Read by | Into |
| --- | --- | --- |
| An ACP `tool_call` / `tool_call_update` content item `{"type": "content", "content": {"type": "image", "data", "mimeType"}}`, or an MCP image block passed on as it is | `AcpJson.image`, on the agent's reader thread (base64 decoded and hashed there) | `AcpJson.ToolCall.images`, at most `MAX_IMAGES` (8) per call; merged like the other fields (an update with none keeps them) |
| A Claude Code stream-json `tool_result`'s `image` blocks, the Messages API's (`source.type: base64`) or an MCP server's (`data`, `mimeType`) | `ClaudeStream.contentImages` | `ToolResult.images`, which `ClaudeUpdates.toolResult` sends on as ACP image content |
| Editora's own `browser_screenshot` (`BrowserTools.screenshotResult`, an MCP image block) | either path above, whichever agent called it | the call's card |
| A picture the user attached (`AgentMention` upload with a picture's extension) | `AgentCoordinator.attachedImages`, which reads nothing: a file reference | `UserPrompt.images` (the ADE's and the IDE panel's send) |

Only `image/png`, `jpeg`, `gif`, `bmp` and `webp` are taken (an SVG is not: it could load more). A picture given by
URL is never fetched. One past `TranscriptImage.MAX_BYTES` (20 MB) is "not kept". The Claude Code CLI's own replay
file (`ClaudeTranscript`) leaves pictures out, so it stays within its 8 MB.

**Memory.** A picture an agent sent is held in memory until its session's log keeps it (within `FLUSH_MILLIS`), then
read from the log's file. Across every transcript at most `TranscriptImage.MEMORY_BUDGET` (64 MB) of pictures no log
kept are held; past that the oldest are let go and show "not kept" (the IDE panel, which writes no log, relies on
this). A picture counts `TranscriptEvent.IMAGE_CHARS` (256) toward the model's `MAX_CHARS`: its bytes are not the
model's.

**Thumbnails** (`AgentImages`, shared by `AgentToolCard`, the ADE's prompt card and the IDE panel's prompt bubble):

- Under a tool row's head, shown whether the row is open or not (a screenshot is what the call was for); on a prompt
  card under its text. At most `THUMB_WIDTH` × `THUMB_HEIGHT` (320 × 240) logical pixels, the aspect kept; the box is
  sized from the header before the picture lands, so the transcript does not jump.
- Decoded off the FX thread (`OffFx`, site `AgentImages.DECODE_SITE`; the read is `TranscriptImage.READ_SITE`), and
  decoded small: JavaFX's decoder scales as it reads, to the box times the screen's output scale (at most 2). Kept by
  picture, `CACHE_BYTES` (24 MB) of pixels, least recently used first, so a card built again shows at once; two cards
  asking for one picture wait for one decode.
- A button (`PressableBox`, a Tab stop): click, Enter or Space opens the viewer. Its accessible name is the file's name
  for a prompt's picture, else the tool's title and "screenshot" (a title that says screenshot) or "image", numbered
  when a call returned several. A picture not kept shows "name: not kept".

**Composer tiles** (`AgentImages.tile`, `AgentPromptAssist.mentionTiles`): a picture attached to a prompt not sent
yet, in the ADE composer, the ADE start screen and the IDE panel, is a `TILE_SIDE` (96 logical px) square over the
chips, the picture fitted inside, with a × that takes it off; the square is there before the picture lands, so the
composer does not jump. `mentionChips` leaves pictures out. It is decoded like a thumbnail (off the FX thread, small)
under its own cache key (`#tile`), so the transcript's thumbnail of the same picture is a second, larger decode. A
drop with a picture and no file is saved and attached as a paste is (`AgentPromptAssist.dropAttachments`): one JavaFX
reads as an image, or a web browser's dragged picture. Google Chrome 159 on Linux (XDND, recorded with a probe
2026-12-13) offers no `image/*` type and no file for a dragged picture: only its bytes as `application/octet-stream`,
its address as `text/plain` and `text/x-moz-url`, an `<img>` as `text/html`, and its own types. So a drag over the
composer is taken when it has files, an image or `application/octet-stream` (types only: no data moves per
`DRAG_OVER`); the drop reads the bytes, takes them only when their header says PNG, JPEG, GIF or WebP
(`pictureExtension`), and writes them as they are (`AgentCoordinator.saveDroppedPicture`, owner-only temporary folder,
deleted on exit). The address is never fetched. Firefox was not checked: a fresh profile opens on its Terms of Use. The start screen's attachments go with the new session's first prompt
(`AdeNewSessionDialog.Request.attachments`); More options… hands them to the New session dialog, which shows them
under First prompt (`Form.attach`) and puts what is left in its request. The start screen empties once the dialog
started a session; a cancel leaves them.

**The viewer** (`AgentImageViewer`): a plain window owned by the one the thumbnail is in, with the owner's style
sheets. The picture is decoded whole off the FX thread (at most `MAX_SIDE`, 8192 px, a side), fitted to the window
with its aspect kept, and let go when the window closes. **Copy Image** (Shortcut+C) puts it on the clipboard as a
picture; **Save As…** (Shortcut+S) writes the picture's own bytes off the FX thread; Esc closes. **Session: Open
Latest Image** (`ade.transcript.openLatestImage`, palette only; the Session menu stays at 20 rows) opens the newest
picture of the session shown (`TranscriptModel.lastImage`, kept as entries arrive); with none it is grayed and says so.

**The log** keeps pictures by reference in a folder beside it: see "Transcript log" in
[ade-sessions.md](ade-sessions.md#transcript-log). A closed session's thumbnails read from there.

**Replies stay `DATA_ONLY`** (decision, for adl to confirm). A reply's `![](…)` loads only a `data:` URI. A local file
from the session's folder was considered and left out: a path can name a network share (on Windows `\\host\share`
is an outbound request that sends the user's credentials), a symlink can lead out of the folder, and checking that
on every render adds disk reads to the streaming path. The agent's pictures reach the transcript as tool results
instead.

**Cost** (`AgentImagesFxTest.fiftyScreenshotsCostTheHeapLittle`, 2026-12-12, Linux, headless): fifty 1280 × 800
screenshots in one session, every card built, took 22 MB more heap than fifty tool calls without them (4.4 MB →
26.3 MB); decoded whole they would be 195 MB. The streaming path gains one empty-list check per tool update.

Tests: `TranscriptImageTest` (header sizes, hash and size, let go once stored, bad and huge data, the user's file read
only when asked, the memory budget, ACP image content), `ClaudeImagesTest` (stream-json in both shapes, a URL never
fetched, into the call's images, the replay file without them), `BrowserScreenshotImageTest` (`browser_screenshot`'s
picture through the CLI as is, as API blocks, and as ACP content, byte for byte), `TranscriptImageStoreTest` (once by
hash, owner-only, the cap drops the oldest, lines name pictures and a reader finds them or says not kept, no path out
of the folder, a session's delete deletes them, the merge keeps them, `lastImage`), `AgentImagesFxTest` (a thumbnail
in a closed card, decoded small and never on the FX thread, not decoded again when rebuilt; the viewer opens, copies,
saves, closes on Esc and lets go; a prompt's picture in the ADE and in the IDE panel; not kept; a closed session's
pictures from its folder, deleted with it; Open Latest Image; the heap; a composer tile is a square, decoded off the FX
thread), `AdeComposerFxTest` / `AgentComposerFxTest` / `AdeStartScreenFxTest` (a pasted or dropped picture is a
tile, not a chip; × takes it off; the start screen sends it with the first prompt; a drop with Chrome's own types,
through real drag events, attaches the picture's bytes), `AgentUploadTest` (a dropped picture's type from its header).

### File links

A file link in an entry (a tool card's location, a reply's path) goes through
`AdeTranscript.openLocation`. It first asks `setOnShowChange`: in a session's own transcript, `AdeSessions.showChange`
shows the Diff pane on that file (`AdePanes.reviewFile` → `AdeDiffPane.reviewFile`, which selects its row once the
agent changes are read) when the agent changed it since the last review. A file it does not take, and any link
pressed with Shift (Shift+click, Shift+Enter), opens in an IDE window as before. A closed chat's preview has no
`setOnShowChange`: its links open in the IDE.

### Following the end

The transcript follows its end until the user scrolls up, and again when they go back to the end, press Ctrl+End or
send a prompt. While it does not follow and something arrives (an entry, or more text of a reply or thought), the
"↓ Latest" pill shows at the bottom right; while a permission or a plan waits it is amber, "↓ Waiting on you". Its
click or Enter scrolls to the end, which the transcript follows again. A request no longer scrolls the view by itself
while the user reads further up (ADE UI/UX review 2026-12-11, C2).

## Syntax colours

Code in the transcript and the Diff pane carries the editor theme's syntax colours, in the ADE window and in the IDE's
agent panel, which share the cards.

| Before, Editora Light | After, Editora Light |
|---|---|
| ![Before, light](images/ade-highlighting/before-light.png) | ![After, light](images/ade-highlighting/after-light.png) |
| **Before, Editora Dark** | **After, Editora Dark** |
| ![Before, dark](images/ade-highlighting/before-dark.png) | ![After, dark](images/ade-highlighting/after-dark.png) |

| Where | Coloured as | Code |
|---|---|---|
| A change in a tool card (Write, Edit, MultiEdit, apply-patch: any ACP `diff` block) and in a permission card | The file's language, found from its name as the editor finds it (`GrammarRegistry.forFileName`). The removed lines (old side) and the added lines (new side) are each tokenized as one text, so a line reads in the context of the lines around it. Removed lines are coloured too | `AgentDiffView`, `CodeSnippets.colour` |
| The Diff pane's hunks | The same, with the hunk's context lines on both sides; only the cells the list builds | `AdeDiffPane.Cell`, `CodeSnippets.colour` |
| A reply's closed fenced block | Its tag, as before. An untagged block only when it plainly is JSON (it parses), XML or HTML (`MarkdownRenderer.sniffedInfo`); else plain | `MarkdownRenderer.highlightedCodeBlock` |
| A reply's fenced block still arriving | Its tag, from where its last pass ended (below) | `MarkdownRenderer.streamingCodeBlock` |
| A tool's output | Only when it plainly is JSON, XML or HTML (`CodeSniff`, JSON checked whole before it is coloured), or one fenced block with a tag. A log, a test run, prose: plain. A shell command line in a card's head keeps `AgentCommandHighlighter` | `AgentToolCard.outputNode`, `CodeSnippets.guess` |

**One engine.** `editor/highlight/SnippetHighlighter` uses the editor's own: the TextMate grammar from
`GrammarRegistry`, `TextMateHighlighter`'s token classes, and so `syntax.css` and the editor theme's sheet for the
colours. A run is a `Text` with `text` and its token class (`.text.keyword`); a plain run takes `.agent-code .text`
(`-color-fg-default`). The ADE window's scene now has `syntax.css` and the editor theme's sheet as an IDE window's
has, swapped when the theme changes (`CodeSheets.apply`, from `AdeController`'s build and `settingsApplied`). Before
that, the ADE's Markdown code blocks carried token classes and no colours.

**Colour is never the only carrier.** A change's line keeps its gutter (`+ `, `- `, two spaces for context) as text
in the line, and its accessible text is the line as it reads. `StyleContrastTest.tokenColoursReadOnTheChangesGroundsInEveryFlagshipPair`
checks every token colour of the four flagship editor themes at 4.5:1 or better on the added ground (success-subtle),
the removed ground (neutral-subtle over the page) and the page. Editora Light's comment, quote, escape, function,
heading and link colours fell under that on the green ground, so its sheet gives them a darker step of the same hue for
agent code alone (`.agent-code .text.comment`); the editor keeps its own.

**Cost.**

- **Off the FX thread.** The FX thread asks and shows the code plain; one worker (`SnippetHighlighter.SITE`, started
  through `OffFx`) tokenizes the queue in order and hands each answer back. The grammar is loaded on the worker when
  it is not loaded yet.
- **Kept by content.** Answers are kept by grammar and code (1 M characters, least recently used first), so a card
  built again (scrolled back, a tool update while it is open) is coloured at once, with no flash of plain text. The
  same code asked for twice before the answer is tokenized once. A tool output that was not JSON after all is kept as
  "plain".
- **Only what shows.** A tool card's body, and so its diff and output, is built only while it is open, and the flow
  builds only the entries on screen. The Diff pane's list builds only the cells it shows.
- **Streaming.** An open fence is tokenized from the line its last pass may not have finished, with the grammar state
  the line before it ended in (`SnippetHighlighter.streaming`, `TextMateHighlighter.analyzeFrom`): a pass costs the
  new lines, not the block. A pass waiting in the queue takes the latest text, so a block is tokenized at most once
  per render tick (`AgentPanel.RENDER_INTERVAL_MILLIS`) whatever the tokens' rate. The lines an earlier pass coloured
  show coloured at once at the next tick; the rest show plain until the pass lands.
- **One node per open block, left where it is.** The tail render (T3) builds the open block again at every tick, and a
  coloured block is many `Text` runs: a new node cost every run its CSS again. So while a block grows,
  `MarkdownRenderer` hands back the same node with only its changed runs replaced (`replaceChangedRuns`). That node
  must not move either: added to a new parent, a JavaFX node is first taken from its old one, so building the render's
  own column took the block out of the transcript, and putting it back applied its whole subtree's CSS again. The tail
  renders of the ADE transcript and the IDE's AI Agent panel render with `keepShown`: a top-level open block already
  shown comes back as a stand-in (`MarkdownRenderer.shown`), and `MarkdownRenderer.replaceBlocks` swaps the tail
  around it. Runs are built with as few nodes as the colours allow: a line break or an indent joins the run before it
  (`streamNodes`). The corner's Copy button, and the panel's Insert and New Tab, read the block's text when pressed.
- **Caps.** A block still arriving past 150 lines or 8,000 characters (`MarkdownRenderer.STREAM_HIGHLIGHT_*`) shows
  plain until it closes; a snippet or output past 800 lines or 32,000 characters (`SnippetHighlighter.MAX_*`) stays
  plain. A change shows its first `AgentToolCard.INLINE_DIFF_LINES` lines, and the rest are counted in "N more lines",
  as before.
- **IDE-only start.** Nothing new runs before the ADE or an agent card asks: the worker starts on the first request.

Tests: `SnippetHighlighterTest` (tokens fall on their words, lines, indent cut, caps, JSON check, languages by file
name), `CodeSnippetsFxTest` (a Java change gets keyword, string and type colours on both sides off the FX thread and
keeps its gutter; an unknown language stays plain and queues nothing; the Diff pane's rows with context; a JSON
output is coloured, a log and broken JSON are not; a fenced output keeps its fence plain; a long output is capped;
cached by content; asked twice, tokenized once; a stream resumes where its last pass ended and fifty tokens make one
pass; a fenced `json` block is coloured and an unknown language is plain; an untagged JSON block is sniffed; a block
still arriving is coloured, keeps its runs from render to render and never leaves its scene, and past the cap it is
plain; the window's sheets), `MarkdownStreamCodeFxTest` (a pass's runs, built with few nodes; a landing pass replaces
only the changed runs; a shown open block comes back as a stand-in only when asked; `replaceBlocks` leaves a node in
both lists where it is; the word an untagged block is given), `AgentPanelStreamFxTest` (the panel's open block keeps
its node in place, and Insert inserts what it shows now), `CodeSniffTest`
(what plainly is JSON, XML or HTML, and what is not; the cache's bound).

## Turns

P2 of [ade-redesign-proposals-2026-12-12.md](ade-redesign-proposals-2026-12-12.md) ("Turns, not logs"): each turn
reads as three parts and a footer, so a long session is a list of questions and answers rather than a log of every
call.

| Running, Editora Light | Finished, Editora Light | Opened, Editora Light |
|---|---|---|
| ![Running](images/ade-redesign-2026-12-12/p2-running-after-light.png) | ![Finished](images/ade-redesign-2026-12-12/p2-done-after-light.png) | ![Opened](images/ade-redesign-2026-12-12/p2-open-after-light.png) |
| **Running, Editora Dark** | **Finished, Editora Dark** | **Opened, Editora Dark** |
| ![Running](images/ade-redesign-2026-12-12/p2-running-after-dark.png) | ![Finished](images/ade-redesign-2026-12-12/p2-done-after-dark.png) | ![Opened](images/ade-redesign-2026-12-12/p2-open-after-dark.png) |

1. **The prompt** is a quiet bubble at the column's end (`AdeTranscriptEntry.BubbleRow`): the frame colour, no border,
   rounded 8 px with a 4 px corner at the bottom end, as wide as its text wants and at most `BUBBLE_SHARE` (80 %) of
   the column. Its hover row (time, Copy, Edit, Rewind; [agent-message-hover.md](agent-message-hover.md)) is under it.
2. **The work** is one line under the prompt (`AdeTranscriptEntry.Work`): its tool calls, thoughts, subagent cards
   and tool lines are its members, each still an entry of its own in the flow, shown only while the work is open.
   - **While the turn runs**, the work shows as the ticker under the transcript (`busyRow`, outside the flow): what
     the agent does now, from the call that runs ("Reading A.java", "Editing README.md", "Running `mvn test`",
     "Searching", "Subagent: Explore the code"), its thinking ("Thinking") or its answer ("Writing the answer"), then
     the turn's time ("0:07") and its steps. Its words change in place, on the tick and when a call starts or ends:
     never per output chunk, and no entry of the flow is laid out for it. A click, Enter or Space on the ticker opens
     the work, whose line then shows "Working · 3 steps" over its cards.
   - **Once the turn ended**, the line says what it did, counted by tool kind (`AdeWorkSummary`): "Worked 41 s · read
     3 files · ran `mvn test` · edited 1 file". Files are counted once each; a single command is named (cut to 40
     characters), more are counted; searches, fetches, deletes, moves, subagents and other steps are counted when
     there are any. The time runs from the turn's `Busy(true)` to its `Busy(false)`, thinking included
     (`TranscriptModel.turnMillis`, kept for the newest `MAX_TURN_TIMES` turns); a turn read from a log says
     "Worked".
   - **Folded or open.** A finished turn's work folds to its line (D1). It stays open when Settings → AI → ADE → Always
     expand the agent's work (`adeAlwaysExpandWork`, off) is on (then a running turn's work shows open too), when the
     user opened it, or when one of its calls failed: then the line ends "1 step failed" in the danger colour with ✗,
     and the failed card shows open (it opens itself on `failed`). The user's own choice holds against the setting and
     the turn's end. The line is a Tab stop: click, Enter or Space opens or folds it; with Alt+↑/↓ on it, Right opens
     and Left folds. Find opens a folded work to show a match in it. The Every step view shows every turn's work open;
     the Summary view folds the steps of an open work into "N steps" lines as before.
3. **The answer** is the reply as prose, in a column at most `AdeTranscript.COLUMN_WIDTH` (720 px at 100 %,
   `UiZoom`) wide, centred in a wider window; every entry and the ticker share it, and a code block takes all of it.
   The replies of a turn stay in the flow, between its work line and its footer.
4. **The footer** (`AdeTranscriptEntry.Footer`) ends each finished turn: a chip per changed file ("Foo.java +3 −1",
   "new" for a created file; the first 8, then "+N more"), **Review** and **Undo** (the turn's `TurnActions`), how long
   it took, and Copy (the turn's answer, as Markdown). A chip runs the turn's Review, which shows the Diff pane on that
   turn's changes (`AdeDiffPane.review(turn)`), then selects the file there (`AdeTranscript.setOnSelectChange`,
   `AdePanes.selectFile`). A turn read from a closed session's log has chips that open the file and no Review or Undo
   (C12). The latest footer holds the recap ([The task list and the recap](#the-task-list-and-the-recap)); what comes
   after the turn ended and before the next began (its files, a failure, a rewind's line) goes above it. The footer
   replaced the "N files changed" line and the wrap-up card, which said the same thing twice.

**Where the turns come from.** Live, a turn begins with `Busy(true)` (the ADE's own sends it before the prompt) or its
prompt, and ends with `Busy(false)`; its `TurnSummary` comes just after, into the footer just made. A replay has no
turn ends (`Busy` is state), so a prompt ends the turn before it, and the attach ends the last one when the agent is
not at work. A turn with no prompt (an Auto-fix turn, a side session's nudge) has its work line where its first step
came.

**Cost.** Grouping changes no entry: the work line, the footer and the "N steps" lines are the view's own entries,
counted outside the model's bound (`viewLines`), and folding is the flow's filter. A new call or thought adds one entry
(hidden while the work is folded, so not built); the ticker's words are a label outside the flow. A reply's chunks take
the streaming path of [A long chat stays fast](#a-long-chat-stays-fast) unchanged. Measured in
[the numbers](#turns-cost).

## The task list and the recap

A turn has two cards (`AdeTurnCards`), as [ade-ui-design.md](ade-ui-design.md) drew them. adl chose them over one
end-of-transcript box on 2026-12-09. The box had been built from the UX comparison's item 8.

- **The task list** is pinned over the transcript, above its scrolling list, so the plan stays in view while the
  transcript scrolls. It shows only while the turn has a task list. The plan that waits for the user is not on it: it
  is the plan card in the transcript (see [The plan card](#the-plan-card)).
- **The recap** (`AdeTurnCards.recapBox`) is in the footer of the turn that ended last ([Turns](#turns)): what the
  footer does not say itself. The next turn takes it away.

| State | When | Task list | Recap |
| --- | --- | --- | --- |
| Hidden | No turn yet; or a turn works and has no plan (the working row says so) | — | — |
| Working | A turn works and the agent sent a plan | ◐ "Tasks · 2 of 4", a progress bar, one row per task with its glyph (☐ ◐ ☑) and status colour. Open while tasks are left | — |
| Plan | The agent's plan waits for the user (see Plan actions) | The tasks, if any, open; the plan card holds ◇ "Plan ready for review · 3 tasks" and Implement, Approve only, Reject, Open plan, More | — |
| Done | The turn ended | Folded to its line, ☑ when every task is done, muted | "Failed" when it failed, "Tasks · 3 of 4", what was answered on a plan; then at most one question and two buttons. Nothing when there is none of that: the footer says the files, Review, Undo and the time |

- **Folding.** Each card's head (chevron, glyph, title) is a button: Enter, Space or a click folds or opens it.
  - The task list opens by itself while tasks are left, opens for a plan that waits, and folds to its line when the
    turn ends. A choice the user made holds until the state changes (a turn ends, a plan comes to wait) or the next
    plan starts.
- **Colours.** Accent while a turn works or a plan waits. Muted once the turn is done, because a finished turn proves
  nothing: green only says "verified" (ICON-18). Danger when it failed.
- **The recap's question and buttons.** `AdeTurnCards.Asker` gets a `Recap` and returns an `Ask`.
  - The `Recap` holds: failed or not, tasks done of all, files and lines changed, the turn's `TurnActions`, and the
    plan note.
  - An `Ask` is at most one question and two `Action`s. The first is drawn as the main button, and `Ask` refuses a
    third.
  - It is asked once per recap that changes, never per transcript event.
  - The ADE sets `AdeRecapAsker` on every chat ([Recap buttons](#recap-buttons)). `WRAP_UP` (Review and Undo when the
    turn changed files) is the default and the asker's fallback. The footer draws the turn's own Review and Undo, so
    the recap does not draw them twice; `ade.recap.first`/`second` still press them.
  - Keep All and Save All stay on the IDE panel's wrap-up card. In the ADE they belong with the Diff pane's Mark as
    reviewed (M4, UX comparison item 3).
- **Older turns.** Each finished turn keeps its footer, with its chips, Review and Undo; the recap is the latest's.
- **Data.** The cards read only model events the transcript already gets: `Plan`, `Busy`, `UserPrompt`, `Failure`,
  `Permission`, `PermissionSettled`, `PlanWait`, `PlanAnswered`, `TurnSummary`, `TurnFiles`, `Cleared`. The Plan and Tasks panes
  read the same events, so all three show the same plan ([ade-side-panes.md](ade-side-panes.md)).

### Plan actions

ACP has no message for "approve this plan". Agents use one of two things it does have, and `AdePlanApproval` (pure,
`AdePlanApprovalTest`) recognises both:

| How the agent asks | Recognised by | Implement | Approve only | Reject | Open plan |
| --- | --- | --- | --- | --- | --- |
| **A permission request**, mid-turn. Claude Code's `ExitPlanMode` asks "Ready to code?" with "Yes, and auto-accept edits" (`allow_always`), "Yes, and manually approve edits" (`allow_once`) and "No, keep planning" (`reject_once`) | The request's tool call has kind `switch_mode` and an allow option | Answers the first `allow_once` (else `allow_always`): the agent leaves plan mode itself and goes on, its edits still asking | The same answer, then the turn is stopped (`session/cancel`), because the agent goes on with the work as soon as it is allowed | Answers `reject_once` (else `reject_always`); a comment goes as a prompt once the turn ends | Shows the Plan pane, with the plan's text |
| **A plan mode.** The turn ends with the plan written, and the agent stays in its plan mode (`session/set_mode` leaves it) | The turn ended (not failed) and the session's current mode is a plan mode: id or name is the word "plan" or "planning" | Switches to the implementing mode, then sends "Implement the plan." | Switches to the implementing mode; sends nothing. "Plan approved: your next prompt starts the work" | Keeps the plan mode; a comment goes as a prompt | Shows the Plan pane |

- **The implementing mode** is the first of `default`, `code`, `edit`, `agent`, `build`, `write`, `act` the agent
  offers, else its first mode that is not a plan mode, not `ask`, and not one that acts without asking (`bypass`,
  `yolo`, `auto`, `full`, `danger`, `trust`). With none, Implement and Approve only are disabled and say why; Reject and
  Open plan still work. Implement answers a request with `allow_once` for the same reason: approving a plan never
  widens what the agent may do without asking. "Implement with auto-accept" is the request's own card in the
  transcript, or the mode picker.
- **An agent with neither** never has a plan waiting. Its plan shows live while it works, and the recap follows
  the recap.
- **The answer is the chat's.** A request answered on the task list is settled in the model, so the card in the transcript
  and the IDE panel show it answered; one answered on a card makes the task list stop waiting. The task list keeps the card's
  grace period (`AgentCoordinator.PERMISSION_GRACE_NANOS`) against a stray click as the plan appears.
- **Comments as prompts.** Reject's comment ("I rejected the plan. Revise it: …") and a comment written on the Plan
  pane go through `AdeChatActions.sendAfterTurn`: sent now when no turn runs, else held by a one-shot view of the chat's
  model and sent when its `Busy(false)` comes, to that chat even if another is shown by then. When that chat can no
  longer take it then (its agent ended with the turn, its IDE window moved on), nothing resumes for it: the comment
  goes to that chat's composer, at once when it is shown, else when it is next shown, and the echo area says so
  (`ade.plan.notSent`, `ade.plan.notSentHidden`; ADE review 2026-12 round 2, A4).
- **Where it lives.** `AdeTranscript.setPlanHost` gives the task list an `AdeTurnCards.PlanHost`: the chat's modes and current
  mode, switch mode, send after the turn, stop the turn, show the Plan pane. `AdeChatActions.ChatPlanHost` implements it
  for a chat the ADE runs and for one an IDE window runs (through that window's `AgentSession`).
- **The wait is the model's** (ADE full review 2026-12-10, T5 and L3). `AgentSession.planWaitAfterTurn` runs as the
  turn's `Busy(false)` comes, whatever view shows the chat. In a plan mode it calls `TranscriptModel.planWait` with the
  plan mode, the implementing mode and the turn's reply (capped at 20,000 characters). That keeps a
  `TranscriptEvent.PlanWait` entry. It returns -1 and keeps nothing when a plan waits already, the turn failed, or this
  turn's plan was answered (a plan rejected in a request leaves the agent in plan mode). Every answer goes through
  `TranscriptModel.answerPlan(id, outcome)`, and the first answer wins: Implement, Approve only, Reject, More, the
  card's own buttons. It keeps a `PlanAnswered` entry. A mode change that leaves plan mode (the composer's picker, or
  the agent's own `current_mode_update`) answers `LEFT` (`AgentSession.modeMoved`). A new prompt and a failure end
  the wait unanswered. So a view built later (the chat shown again, the split's other side) replays the wait and its
  answer. A plan rejected once never waits again, and one still waiting keeps working buttons.
- **Idle release** counts a waiting plan as pending (`AdeIdleRelease.states`, `TranscriptModel.planWaits`). An agent
  released while its plan waited had no session left for Implement to switch the mode of (L3).

#### The plan card

ADE full review 2026-12-10, U2 and decision 2: one card per plan, in the transcript, holds the plan and its actions.
It replaced the plan actions on the task list and the permission card that showed the same request a second time.

- **Where.** A plan request's `Permission` entry builds an `AdePlanCard` instead of an `AgentPermissionCard`. A plan
  mode's `PlanWait` entry builds one under the reply ("The plan is the agent's reply above"), so the plan is not shown
  twice. Both come from `AdeTurnCards.planCard(id, …)`: the live card while that plan waits (its actions wait in
  the decision dock, `AdeTurnCards.planActionsView`, P3); else a read-only card that says how it was answered. The entry stays `live()` while unanswered, so the cache
  never evicts the card with the buttons.
- **The plan.** A request's plan text is rendered as Markdown off the FX thread (`OffFx`, site
  `AdePlanCard.parse`), the plain text showing until then. Past 20 lines (`FOLD_LINES`) it shows its head and **Show
  the whole plan (N lines)**. Its Copy row copies the plan.
- **Actions.** Implement, Approve only, Reject and Open plan, named with their command's chord (`CommandTips.name`).
  **More** lists the request's own options in the agent's words, and answers with the one picked; a plan mode has
  none, so it is hidden.
- **Answered.** The buttons go, and the head says how: "Plan approved: the agent carries it out" (Implement), "Plan
  approved: your next prompt starts the work" (Approve only), "Plan rejected", "Plan not answered: plan mode was left",
  "Plan not answered". The plan stays to be read. The glyph is ✓, ✗ or ·, and the card is muted (`:answered`) or
  marked rejected (`:rejected`).
- **Focus (T15).** If the keyboard was inside the card when its buttons went, `PlanHost.focusComposer` gives it to the
  chat's composer (`AdeChatActions.ChatPlanHost`).

#### Plans an agent writes

ACP v2 plan, V1 (docs/ade-acp-v2.md). Editora offers `clientCapabilities.plan`, unstable in ACP v1, so an agent can
send a plan as a plan (`plan_update`) and take it back (`plan_removed`). codex-acp does, for the plan Codex writes in
its Plan collaboration mode; without the capability it sends that plan as its reply. Each plan has a `planId`, and each
update replaces the whole plan with that id.

- **Kinds.** An `items` plan is a task list, shown as a `plan` update's is (the task list, the Plan pane). A `markdown`
  plan is `TranscriptEvent.PlanText`. A `file` plan is a link to its file, as Markdown. A `plan_removed` of the task
  list empties it; of a Markdown plan it is `TranscriptEvent.PlanRemoved`.
- **One card, rewritten.** `TranscriptModel` keeps a `PlanText` where the plan first came and gives its latest text in
  that place, as it does a tool call's updates. A codex-acp plan comes as snapshots every 150 ms while Codex writes
  it, and is one entry. The ADE shows it as an `AdePlanCard.written` card: "The agent's plan", not amber, since there
  is nothing to approve. The card renders the new text at most every 400 ms (`AdePlanCard.REWRITE_MILLIS`). The IDE
  panel shows it as a message headed the same way (`AgentPanel.planText`), on the same throttle. Taken back, the head
  says "Plan taken back by the agent" and the text stays to be read.
- **The Plan pane** shows the latest Markdown plan over the tasks while no plan waits for approval or was approved. It
  keeps it across prompts until the agent rewrites it, takes it back or the chat is cleared.
- **Approving it.** After a plan, Codex asks "Implement this plan?" with a `switch_mode` permission request, the
  plan approval of "Plan actions". The request carries the plan only in `rawInput.plan`, with no content, so
  `AcpJson.toolCall` takes that as the call's text. That is the text the approval card and the Plan pane show, as
  they show Claude Code's plan, rather than just the request's title.
- **One plan, one card.** A plan the agent asks to have approved is shown once, on the approval card. Codex writes
  the plan, then asks with the same text; Claude Code (claude-agent-acp) asks "Approve Plan" with the plan, then
  sends the plan approved as `plan_update` `plan-mode`. `AgentSession` tells the model the text of each plan request
  before it is asked (`TranscriptModel.planAsked`), and the model marks a written plan with the same text, kept or
  written later, `PlanText.asked` (`samePlan`: line ends and outer blank space aside; the last
  `ASKED_PLANS_KEPT` texts). The ADE hides its card, the IDE panel its message, the log writes `"asked": true`, and
  the History pane lists the plan as the request's only. A plan with other text, under the same id or not, shows as
  before.
- **Log and History.** The log writes one `planText` line per plan per hand-over, not one per snapshot
  (`AdeTranscriptLog`), and a `planRemoved` line. The History pane lists each plan once, as last written.
- **Tests.** `AcpPlanUpdateTest`, `TranscriptPlanTextTest`, `AgentPlanTextFxTest` (FakeAcpAgent `#planwrite` and
  `#planremove`).

### Recap buttons

UX comparison item 8, M5's half. `AdeRecapAsker` makes the recap's question and buttons act.

**Where they come from.**

1. **The agent's offer.** An agent may end its last reply with one HTML comment, which the transcript does not show
   (the Markdown renderer drops comments):

   ```text
   <!-- editora:ask {"question": "Run the tests now?", "buttons": [
     {"label": "Yes, run them", "reply": "Yes, run the tests."},
     {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
   ```

   Its question becomes the recap's question, and its first two buttons become the recap's buttons. The offer counts
   only when nothing but white space follows it, it is in the last 4,000 characters, and its JSON is well formed. A
   question is cut to 200 characters, a label to 40 and a reply to 2,000, each on one line. No agent sends this by
   itself. Ask for it in the project's `AGENTS.md` or `CLAUDE.md`. Editora Agent's own prompt does not ask for it
   yet.
2. **Editora's own recap** (`AdeTurnCards.WRAP_UP`). When the agent offers no buttons, the recap keeps Review (the
   Diff pane on that turn) and Undo (the turn's files put back, after asking). An agent question with no buttons is
   shown above these two.

**What a button does.**

| Kind | Written as | Does |
| --- | --- | --- |
| Reply | `{"label": …, "reply": …}`; no `reply` sends the label | Sends the text as the chat's next prompt, through `AdeChatActions.sendAfterTurn`: now, or when a running turn ends |
| A pane on the allowlist | `{"label": …, "command": "tool.adeDiff"}` | Runs that ADE window command. A pane already shown takes the focus, so the command does not hide it |
| An action on the allowlist | `{"label": …, "command": "ade.commit"}` | Runs the command its menu entry runs, which asks first. The button shows Editora's own name for it, not the agent's label. Grayed with the reason when it cannot act now |
| Any other command | `{"label": …, "command": "file.delete"}` | Shown as muted text (`.ade-box-offered`). Its tooltip and accessible help say why: "Offered by the agent, not run". It is never run |

The allowlist (`AdeRecapAsker.ALLOWED`) is the side panes' show commands (`AdeRecapAsker.PANES`): `tool.adeDiff`
(Open Diff), `tool.adePr` (Open PR), `tool.adeRunTest` (the Run / Test pane), `tool.adePlan`, `tool.adeTasks`,
`tool.adeTerminal`, `tool.adeFiles` and `tool.adeProblems`, each of which only shows a pane; and since gap G3 of
[ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md) (decision 2) six actions (`AdeRecapAsker.ACTIONS`):

| Command | Button | What pressing it does |
| --- | --- | --- |
| `ade.commit` | Commit… | The Commit question: the files ticked and the message ([ade-worktrees.md](ade-worktrees.md#commit)) |
| `ade.openPr` | Open PR… | The Open PR question, before anything is pushed or opened |
| `ade.session.merge` | Merge into Base… | The ways back's question, before the base moves |
| `ade.pr.fixChecks` | Fix Checks | A prompt about the failing checks in the composer, never sent by itself |
| `ade.archiveSession` | Archive Session | Archive, as the menu's: Undo in the echo area; a running turn and the worktree's removal ask |
| `ade.newSideSession` | New Side Session… | The New Side Session dialog, for its brief |

None runs without its own question (Fix Checks only drafts, Archive offers Undo), so text the agent wrote can never
change anything by itself, and the user still has to press the button. Push, Cherry-pick, Hand off and Delete are not
on the list. An action's button is labelled with Editora's own name (`AdeRecapAsker.actionLabel`), so a button can
never say one thing and do another. Its reason not to act now comes from the window
(`AdeSessions.unavailableFor`: the header's reasons for the recap's own session, which in the split view may be the
other side's, no pull request or no failing check, a pull request already open, a side session the catalog refuses).
It is asked as the card shows, as the pointer comes to the buttons and as a button takes the focus
(`AdeTurnCards.grayBlocked`). A grayed button stays a button, drawn at 45 % (`:blocked`), so its tooltip shows the
reason and the keyboard reaches it; pressed, it says the reason in the echo area and runs nothing, and the recap
commands' palette rows are grayed with the same reason (`AdeTurnCards.recapButtonBlocked`). Before running, the
button makes the side that shows its session the focused one (`AdeChatActions.Host.focusOn`), so an action never
acts on another session than the card's.

An ADE chat's agent is told about the buttons in Editora's MCP server's instructions
(`McpToolCatalog.RECAP_INSTRUCTIONS`, sent only to a chat's relay, beside the browser tools' word); an agent not
offered Editora's tools learns it from the project's `AGENTS.md` or `CLAUDE.md`. A reply button only sends text to the agent,
whose tool calls ask permission as usual. To have the tests run, an agent offers a reply ("Run the tests"), not a
command. An allowed command that the window does not have yet says so in the echo area.

A button's tooltip and accessible help say what it does: "Sends "…" as your next prompt" or "Runs Diff". A reply
button whose text is not its label (but for case and spaces, `AdeRecapAsker.sendsLabel`) does not send it: the text
goes into the composer for the user to read and send with Enter ("Puts "…" in the composer"). Up to 2,000 characters
the agent wrote are never sent unseen (decision 7 of the 2026-12-11 UI/UX review). An action's tooltip says what it
opens ("Opens Commit…: you see the files and the message, and nothing is committed until you say so"). Tests:
`AdeRecapAskerFxTest`, and `AdeCommitFxTest` for the actions in a real window.

### Keyboard and access

- The task list is a region of its own in the window's region cycle (`window.other`, Alt+PgDn / Alt+PgUp, `C-x o`):
  sidebar → transcript → task list → side pane, while it shows (`AdeWindow.Content.taskCard`, ACC-06). The cycle
  focuses its head. It sits inside the transcript column, so the column's own stop skips it.
- A turn's work line and footer are in the transcript's flow: Tab reaches the line, the chips, Review, Undo and Copy.
  The line is a button named by its words ("…. A step failed." when one did); its help says Enter or Space opens or
  folds it. A chip is named "Foo.java, 3 lines added, 1 removed"; the footer "End of the turn". The ticker is a Tab
  stop once the turn has a step, named by its words.
- Each head is a button named by its title. Its help is "Press to fold" or "Press to show the tasks". The task list
  is named "Task list" and the recap "Turn recap". Implement,
  Approve only, Reject and Open plan are buttons in the Tab order, named by their text; a disabled one says why on a line beside
  them and in its accessible help (KBD-04). Reject's comment field is named; Enter sends, Esc goes back to the buttons.
- The state is never colour alone (ACC-05): each state has its own glyph (◐ ◇ ☑ ✓ ✗) and each task its own (☐ ◐ ☑).
- Every button on the cards is a command too (KBD-01; the M6 audit's P1, 2026-12-09), with no default chord:

  | Command | Runs | Session menu |
  | --- | --- | --- |
  | `ade.plan.implement`, `ade.plan.approveOnly`, `ade.plan.reject`, `ade.plan.open` | Implement, Approve only, Reject (the comment field, focused) and Open plan | yes |
  | `ade.turn.review`, `ade.turn.undo` | The last turn's Review and Undo (its footer's), from the turn's `TurnActions`, whatever the `Asker` drew | yes |
  | `ade.turn.retry` | The last turn's failure's Retry, once; the next turn drops it | yes |
  | `ade.recap.first`, `ade.recap.second` | The recap's first and second button, the agent's own included (Review and Undo, drawn on the footer, count) | palette only |
  | `ade.turn.askToVerify` | The recap's Ask the Agent to verify (H6, [ade-sessions.md](ade-sessions.md#turn-evidence)): drafts the message, never sends | palette only |

  Each acts only while its card shows. Otherwise its menu row and its palette line are grayed and say why
  (`AdeWindow.Content.unavailable`, KBD-04), and running it says the same in the echo area. The transcript tells
  the window when what they can act on changes (`AdeTranscript.setOnAvailabilityChanged`, a few times per turn), so
  the menu bar reads its rows again even where a menu opens without telling (the macOS system bar).

### Tests

| Test | What it covers |
| --- | --- |
| `AdeTurnsFxTest` | P2's turns: the prompt bubble (its share of the column, its end, its corner); a finished turn's work folded to one line with its counts; the ticker's words changing in place, with no layout of the flow on a tick; the work line opening to its cards and folding again; the setting opening the work while it runs and after; a failed call keeping the work open with ✗ and its card open; one footer with chips, Review and Undo and no second summary; a chip running its own turn's Review and selecting its file; the answer column's width and centre; the IDE panel unchanged; the summary's counts |
| `AdeTurnCardsFxTest` | Where each card shows (the task list pinned over the flow; the footer the last entry, above-it lines, the recap gone with the next turn, after a replay, after a clear); the states as a turn runs, ends, fails and clears; the live plan; folding; the recap's line, Review and Undo on the footer, the `Asker` hook and its two-button limit; no rows built or asks while folded or hidden; Implement, Approve only, Reject with a comment and Open plan for a plan request and for a plan mode; the grace period; no safe mode to implement in; an agent with neither; names and focus |
| `AdePlanActionsFxTest` | Against `FakeAcpAgent` in the ADE window: Implement leaves a plan mode and the agent gets "Implement the plan." in Code; a Claude Code style request rejected with a comment, then implemented; Open plan shows the plan's text; a Plan pane comment about the selected task reaches the agent; the region cycle reaches the task list, and the transcript's stop never lands in it |
| `AdeCardCommandsFxTest` | Every card button is a registered command with a Session menu row (the recap buttons palette-only), grayed with its reason while its card does not show; Implement, Approve only, Reject, Open plan, Review and Retry run from their commands; Retry is the last turn's only |
| `AdePlanApprovalTest` | Which requests and modes are a plan waiting, and which answer and mode each action picks |

`FakeAcpAgent` has a `plan` scenario (a plan mode, the session in it; each prompt echoed with the mode) and a
`#planask` prompt (Claude Code's `ExitPlanMode` request; an allow answer sends `current_mode_update`).

### The IDE panel keeps its own plan checklist and wrap-up card

The AI Agent panel does not adopt these cards in this change:

- the panel's plan checklist and wrap-up card are covered by its own tests, and the panel ships on `master` while the
  ADE is alpha on `feat/ade`;
- the plan actions need a `PlanHost`, which the panel's `AgentCoordinator` would have to provide, with its own Stop,
  mode picker and prompt queue;
- the dogfood check (ade-plan.md) is meant to compare the two layouts before either is changed for the other.

`AdeTurnCards` takes only a model, a `PlanHost`, a clock and a file opener, so the panel can adopt it after the
dogfood check without changes to it.

## Rewind to here

UX comparison item 12. Rewind to Here on a user prompt puts back the files that turn and every later turn of the chat
changed, as they were before that turn. It acts on files only.

**Where.** It is the ↶ button on the prompt card's hover row (U10; `.ade-prompt-rewind`, on the row under the card
with its time, Copy and Edit, shown while the pointer is over the card or the keyboard is in it, still a Tab stop;
[agent-message-hover.md](agent-message-hover.md)), on the prompt card's context menu,
and on the **Session: Rewind to Here…** command (`ade.rewind`, also a row of the Session menu's Plan and Turn submenu). The cards take no focus, so the Menu key and Shift+F10 on the transcript open the menu of
the newest prompt on screen, under its card (`AdeTranscript.showPromptMenuFromKeyboard`, MENU-09). The card's row is
not tagged with `ade.rewind`: the command opens a picker, the row rewinds its own prompt (MENU-15).
The command has no default chord, because the keymaps belong to the sidebar and keys work. It lists the chat's
prompts that can still be rewound, newest first, in a picker card in the window's overlay (QuickOpen, as every list
choice is; one prompt is taken without asking).

**What it does, in order.**

1. **A working chat refuses.** If a turn runs, the echo area says "stop it, or let its turn end", and nothing else
   happens. The check runs again after the question, in case a turn started while the question was up.
2. **It finds the turns.** `AgentRewindBook` (one per `AgentSession`) records, for each prompt, the change-set turn it
   began (`AgentSession.beginTurn` gets the number from `AgentChangeSets.beginTurn`), when the turn ran, the files it
   changed (and which it created), and a hash of each file as the agent left it. The turn summary's off-FX read,
   which already reads each file once for the line counts, works out those hashes. The book keeps paths and hashes,
   not texts, for the newest 100 turns. A prompt the book does not have is refused: one sent before the chat was
   opened here, for example.
3. **It reads each file** off the FX thread (`AdeRewind.read`) and decides where its text comes from:

   | The file | Goes back to | Source |
   | --- | --- | --- |
   | As the agent left it (hash equal) | Its text before the oldest rewound turn that changed it | The change sets |
   | Edited since (hash differs), or its text dropped by the change sets | Local History's version from before that turn: the oldest copy saved while the turn ran (the one taken before its first write), else the newest saved before it began (`AdeRewind.pick`) | Local History |
   | Edited since, and Local History has no copy | The change sets' text, flagged "your edits since are replaced" | The change sets |
   | Dropped by the change sets, and Local History has no copy | Left as it is, and listed | — |
   | Created by a rewound turn | Left as it is, and listed, as Revert Turn leaves it | — |
   | Already as it was | Not listed | — |

   Turns go newest first, so a file several turns changed goes back to its text before the oldest of them. A file
   that no rewound turn changed is never touched.
4. **It asks first.** The question lists every file, what happens to it and where its text comes from (the first 20
   files, then a count), each named from the chat's folder when it is inside it (`AdeRewind.Host.root`,
   `AdeRewind.shown`). It also says plainly that the agent still remembers those turns, and its button says what
   happens: **Rewind and Edit**. Nothing changes before the answer.
5. **It puts the files back** with `AgentSession.putBack`. An open file is restored as one undoable edit. A closed
   file gets a conditional write, with a Local History copy first. Each file is put back only if it still holds what
   the question was worked out from. One typed into meanwhile is left alone and named in the echo area. If any file
   could not be put back, nothing is marked: the transcript gets a line saying how many were put back and which were
   not, the agent's next prompt is told about the ones that were, and Rewind to Here can be run again for the rest
   (full review W9).
6. **Afterwards**, the transcript gets a `Rewound` entry: the rewound prompts are marked, and a line says how many
   files were put back. The book marks those turns, so they are not offered again. The first rewound prompt goes
   back into the composer, to edit and send again. That prompt belongs to its chat: opening another chat takes it
   out of the composer, as edited, and showing its chat again puts it back, until it is sent. It is that chat's draft
   like any text typed for it ([ade-sessions.md](ade-sessions.md#the-transcript-and-the-composer)); a chat no side
   shows gets the prompt as its draft.

**The Claude Code CLI's context is rewound** when the user picks **Files and Conversation** (G6; the question is then a
choice, `AdeRewind.scopeQuestion`, and the default): once every file went back, `Host.rewindConversation` restarts its
CLI at the last message before the rewound prompt, and the transcript says so with no note to the agent
([ade-sessions.md](ade-sessions.md#rewinding-the-conversation)). A partial rewind leaves the conversation as it is.

**Other agents' context is not rewound.** ACP has `session/load`, `session/resume`, `session/cancel` and the mode and
model setters, but no message to drop turns from an agent's context. Every other agent Editora runs keeps what it
did, and so does the CLI under **Files Only**. So Editora tells it instead. The chat holds a note (`AdeChat.rewindNote`), and the next prompt carries it. It
names the turns, the files put back and the files left, and asks the agent to read the files again before it changes
them. For an ADE chat the note is the prompt's context, shown muted under the prompt card. For a chat an IDE window
runs, it goes in front of the prompt text. The note lives only in memory: after a restart it is gone, and so is the
book. The agent's next read of each file gets the file as it is now, because `putBack` forgets what the agent was
last served. A real rewind of the in-process Editora Agent's own history is possible, since Editora holds that
history, and is a follow-up.

**The IDE panel has no Rewind.** Its prompt bubble is not one of the shared cells. It is built in `AgentPanel`'s own
code, which still waits for the shared `Transcript` extraction (item 4 of `ade-ui-design.md`). Its change sets are
also the window's, shared with MCP and terminal turns. A chat that an IDE window runs can still be rewound from the
ADE: the ADE uses that window's `AgentSession` and its book. The panel shows the `Rewound` line, and its Revert Turn
works as before.

Tests: `AdeRewindFxTest` (one turn; three turns; from the middle; edited since, with and without Local History; a
turn the change sets dropped; busy before and during the question; declined; unknown and already rewound; a file
typed into while asked; `pick`), `AdeRewindSessionsFxTest` (the ADE window: two turns rewound from the first
prompt's menu, the composer refilled, the note sent with the next prompt, the command's list, a working chat
refused), `TranscriptModelTest` (prompt numbering, `lastReply`, the `Rewound` entry).


### Turn checkpoints

Docs/ade-harness-wants.md, H4 (`AdeTurnCheckpoints`). In a Git repository each ADE chat snapshots the repository's
working tree as each turn starts (before the prompt goes: `AgentSession.beginTurn` starts it on the chat's own thread,
and `send` waits for it, at most `CHECKPOINT_WAIT_MILLIS`, 3 s) and as it ends. Each snapshot is a tree written through
an index of the chat's own (`GIT_INDEX_FILE` = `<git dir>/editora-turns/<chat>.index`, first copied from the
repository's index so `git add -A` rereads only files whose size or time moved: about 20 ms on Editora's 9,283 files,
300 ms for a chat's first). The trees are kept as `refs/editora/turns/<chat>/<n>` and `<n>-end`. The user's index,
stash, branch and working tree are never touched; ignored files are not covered.

- **Rewind** adds every file that differs between the oldest rewound turn's start tree and the files now, and that no
  rewound turn's change set names: back to the tree's text (`Source.CHECKPOINT`), or, not in the tree,
  removed (`Source.CHECKPOINT_NEW`, through `AgentSession.remove`, which refuses a file open in a window or changed
  since). A file that is not text is listed and left.
- **The Diff pane's turn scope** adds the files that differ between the turn's start and end trees and that its change
  set does not know (`AdeDiffPane.checkpointed`), compared with the start tree's text.
- The refs and the index are deleted when the chat is archived or deleted (`AdeChatLifecycle.dropCheckpoints`, off
  the FX thread). A chat's checkpoints are only used while its rewind book is (this run of the app): refs left by a
  crash stay until the chat is archived or deleted.
- Later: turn Undo for a turn whose only changes came through a shell (it has no summary bar yet), and a turn scope
  for such a turn in the Diff pane.

### Edit and rerun, Fork from here

Docs/ade-harness-wants.md, H10. Two more buttons on a prompt's hover row and rows in its context menu, set by
`AdeTranscript.setSteering` (`AdeSessions` gives each ADE transcript one; the IDE panel has none).

**Edit and rerun** (`.ade-prompt-rerun`, offered and greyed exactly as ↶ is) puts an inline editor in place of the
prompt's card (`AdeTranscriptEntry.Prompt.editAndRerun`; Enter sends, Shift+Enter is a new line, Esc or Cancel puts
the card back; while a turn runs, Enter keeps the text and says why). Nothing changes until it is sent. Then
`AdeChatActions.rerun` runs `AdeRewind.rerun`: the rewind above, with three differences.

- The scope is not asked: the conversation goes back too wherever the agent can (`Host.rewindsConversation`), since
  a rerun means the turn never happened. The plan is shown (`AdeRewind.rerunQuestion`, button **Rewind and Rerun**)
  only when some file would change.
- Once done, `Host.rerun` sends the edited text as the chat's next prompt, with the files note before it when the
  agent keeps its conversation (or when its rewind failed). For the CLI it is sent after the conversation rewind
  answers, so it runs on the shorter conversation.
- When the rewind does not go (refused, answered no, no file went back), the edited text goes to the composer unsent
  (`AdeRewind.keep`).

The plan said the action rewinds first and then opens the editor; it opens the editor first, so Esc costs nothing.

**Fork from here** (`.ade-prompt-fork`; shown while `Steering.canFork`: a turn that ended, or one before the latest)
calls `AdeChatLifecycle.forkAt`. It starts a new top-level session titled "<parent> (fork at turn N)", with the
parent's agent, model and mode and no first prompt:

1. **Where.** In a Git repository, a new worktree (the cap and its question as for New session), cut from the
   parent's branch when it has a worktree, else from the branch checked out (`AdeSideSessions.Offer`). Off the FX
   thread, `AdeTurnCheckpoints.restoreInto` makes its files the turn's end checkpoint (`<n>-end`, else the next
   turn's start): `git read-tree -u --reset <tree>`, then `git reset -q`, so the index stays at the commit and the
   turn's work shows as uncommitted changes. Ignored files are left. No checkpoint, or git refusing, is a line in the
   fork's transcript. Outside a repository the fork works in the parent's folder.
2. **The conversation.** For an agent that copies one (`AgentSession.forksConversation`: the Claude Code CLI) with a
   known end (`TranscriptModel.endPoint`: the last message named before the next turn's prompt, or the last one so
   far for the latest turn once it ended), the session starts as a copy ending there:
   `AgentSession.forkFrom(parent, at)` → `session/new` with `_meta.editora.forkFrom` and `_meta.editora.forkAt` →
   `--resume <parent's CLI session> --resume-session-at <at> --fork-session`. Otherwise `AdeForkAt.note` (the
   prompts and replies up to the turn as `<user>`/`<agent>` text, rewound turns left out, its last 6,000 characters)
   goes with the first prompt (`AdeChat.forkNote`, sent before it and not shown under it); a line in the transcript
   says so. That stays the ACP agents' way until ACP v2's fork ([ade-acp-v2.md](ade-acp-v2.md)).

Tests: `AdeEditRerunFxTest` (the rewind a rerun runs: no scope question, no question without files, the note for an
agent that keeps its conversation, no, a failed conversation rewind, a file that would not go back; the editor:
Enter, Shift+Enter, Esc, a running turn; Fork from here's visibility), `AdeForkAtTest` (`endPoint`, the note, rewound
turns, the cap), `AdeTurnCheckpointTest` (`restoreInto` into a second worktree), `ClaudeCodeAgentTurnsTest` (the
CLI's argv for `forkAt`, a bad id refused), `AdeForkAtFxTest` (the ADE window with the fake agent: a fork's worktree
holds the turn's files and its first prompt carries the note; Edit and rerun puts a file back and sends the edit).

## A long chat stays fast

The transcript is a Flowless `VirtualFlow`, the one the editor and the Run console use. Every event becomes an
`AdeTranscriptEntry`, which is plain data. The flow builds a node only for the entries on screen. The last
`NODE_CACHE` (120) built nodes are kept, so scrolling back does not render a reply again. An entry whose node was let
go rebuilds it from its data, in its current state: a call finished since, or a permission answered in the IDE.
Entries still changing are never let go:

- a reply still streaming;
- a thought still going;
- a call still running;
- a request still waiting (its line changes once it is answered).

The view stays inside the model's own bounds (`TranscriptModel.MAX_ENTRIES`, 20,000, and `MAX_CHARS`, 1 M
characters). Past them, the oldest entries go in one list change, and the first line says "Earlier turns are not shown
here. Search Sessions finds them in the session's log." (`AdeTranscriptEntry.Earlier`). A view attached to a model that
dropped entries (`TranscriptModel.droppedEarlier`) starts with that line too. A tool call counts its title, command, output and
diff lines toward `MAX_CHARS`, and the model keeps one merged state per call, not each update (T4).

`AdeTranscriptCostFxTest` budgets this in counts, not times, like `PerfBudgetFxTest`. Each value is printed as a
`PERF-BUDGET ade_transcript.*` line:

| Measured on 2026-12-08 (Linux, headless, 900×700) | Value | Budget |
|---|---|---|
| Nodes built to show the end of a 20,000-entry chat (5,000 turns; a call's updates are one entry) | 39 | 50 |
| Scene nodes under the transcript then | 430 | 540 |
| Entries holding a node after jumping to the start, the middle and the end | 117 | `NODE_CACHE` (120) |
| Entries after 24,000 more arrive live | 20,001 | `MAX_ENTRIES`, and the earlier-turns line |
| Attaching late to the 20,000-entry chat | 10–17 ms | printed, not budgeted |

### Turns' cost

P2 ([Turns](#turns)) measured with a probe run against `origin/feat/ade` (before) and this branch (after), 2026-12-13,
Linux, headless, 900×700, the shared build machine under load; medians of 5 rounds after 2 warm-up rounds, FX-thread
CPU and allocation from `ThreadMXBean`, pulse layout time from the scene's pulse listeners:

| Stream 1,000 reply chunks into a 5,000-entry chat | Before | After |
|---|---|---|
| Wall time | 867 ms | 781 ms |
| FX-thread CPU | 610 ms | 457 ms |
| FX-thread allocation | 304 MB | 304 MB |
| Layout time in pulses (sum / longest) | 414 / 159 ms | 323 / 133 ms |

| A whole turn live: 30 thought chunks, 40 calls (each pending, then done, with 3 reply chunks), 300 reply chunks, its end | Before | After |
|---|---|---|
| Wall time | 431 ms | 384 ms |
| FX-thread CPU | 287 ms | 183 ms |
| FX-thread allocation | 107 MB | 94 MB |
| Layout time in pulses (sum / longest) | 190 / 49 ms | 106 / 25 ms |

The stream's allocation is the same: a reply's chunks take #2358's path unchanged
(`aStreamedChunkCostsTheSameHoweverLongTheReply` still holds). The turn costs less because its calls and thoughts are
folded under the work line while it runs, so their cards are not built; the ticker's words are a label outside the
flow (`AdeTurnsFxTest.theTickerSaysWhatTheTurnDoesInPlace` checks a tick leaves the flow laid out). The machine's load
moved the before runs more than the after ones (the stream's CPU spread was 483–803 ms before), so read the stream's
gain as "no worse".

### The cards' cost

The cards never see reply or thought chunks: the transcript's switch hands them only the events in Data above, which
come a few times per turn. A hidden card works out nothing. While the task list is folded, a new plan changes only
its head line; the task rows are built when they show, once, for the latest plan. The recap's question and buttons are
asked for once per recap that changes. `AdeTurnCardsFxTest.foldedOrHiddenItBuildsNoRowsPerPlanAndNothingForReplyChunks`
counts both (`rowBuilds`, `asks`): 50 plans and 50 chunks while folded build no row; 100 chunks and thoughts later
build and ask nothing.

## Attaching late

`attach()` asks the model for what it kept (`TranscriptModel.attach`). While the replay runs, entries collect in a
list. They go into the flow in one change, and the view opens at the end of the chat. Then every event arrives as it
happens. The replay keeps state as it was:

- A permission answered before the view came shows answered (`AgentPermissionCard.settledElsewhere`). One still
  waiting can be answered here.
- A tool call shows its latest status.
- A reply that is still streaming goes on growing with the next chunk.

The view did not see the time a replayed call or thought took, so it shows none. A thought then says "Thought"
(`agent.thought`), not "Thought for 0.0 s". A call begun before the view came and finished after shows no duration.
Without that rule, a start of 0 made such a call show "10427 min".

## Permissions in two windows

A card answered here calls `TranscriptModel.settlePermission`. The model tells every view, and the other cards show
the answer. `answerPermission(kind)` answers the oldest request still waiting, as the `agent.permission.*` commands
do in the panel. If the request's card was never built (scrolled out of view), it settles the request through the
model directly. The grace period against a stray click (`AgentCoordinator.PERMISSION_GRACE_NANOS`) applies to a card
that is shown. `AdeTranscriptFxTest.aRequestAnsweredInOneViewIsAnsweredInTheOther` checks both directions against a
real `AgentPanel` and `AgentPanelView`.

The ADE's card (`AgentPermissionCard.forAde`, U9; the IDE panel's is unchanged): Reject is quiet
(`.ade-permission-reject`), not the red button that outweighed Allow once. A title that only repeats the command is
dropped, so the command shows once, as code. The hint names the window's Allow and Reject chords. **Reject with a
reason…** opens a field: **Reject and send** denies once and sends the text as the next prompt, through
`AdeChatActions.sendAfterTurn` ("I rejected your last request. Do this instead: …"); Esc in the field closes it. An
answered card folds to one line: ✓ or ✗, the answer, what was asked. Tests: `AdePermissionCardFxTest`.

## Questions

G2 of [ade-ccd-gaps-2026-12-11.md](ade-ccd-gaps-2026-12-11.md): the agent can ask the user multiple-choice
questions, as Claude Code Desktop's `AskUserQuestion` does.

**Wire.** ACP has no request for this, so a question is a `session/request_permission` whose params carry the
questions in `_meta.questions` (`agent/AcpQuestions`: one to four, each `header`, `question`, two to four `options` of
`label`, `description` and an optional `preview`, and `multiSelect`). It also has two plain options,
`editora.question.answer` (`allow_once`) and `editora.question.decline` (`reject_once`), so a client that knows no
questions can still decline. The answer is `editora.question.answer` with `_meta.answers`, question text to answer
(a multi-select's labels joined with ", ", an Other answer as typed). Between the card and `AcpClient` the answer
travels as the option id `editora.question.answer:{json}` (`AcpQuestions.answered`), the only thing a settled request
carries through `TranscriptModel` and its views; `AcpJson.permissionOutcome` turns it into the option and its
`_meta`.

**Claude Code.** `ClaudeCli.command` no longer passes `--disallowed-tools AskUserQuestion`. The CLI asks for the tool
through `--permission-prompt-tool stdio` like any permission (`can_use_tool`, with `requires_user_interaction`);
`ClaudeCodeAgent.question` asks the client, then allows the tool with `updatedInput` = the input plus `answers`,
which is what the Agent SDK's `canUseTool` returns and what the CLI took in the recording
(`src/test/resources/com/editora/claudecli/ask-question.jsonl`, CLI 2.1.332: its tool result reads "Your questions
have been answered: …"). A decline denies the tool, without interrupting the turn; a card the turn left unanswered
denies and interrupts, as a permission does. AI actions (`ClaudeCli.actionCommand`) run with `--tools=`, so they have
no `AskUserQuestion` to ask: there is no transcript to show a card in.

**The card.** `AgentPermissionCard` shows a question request with `AgentQuestionForm` in place of its answers, in the
ADE and the IDE panel alike: each question under its header chip, radio buttons (one answer) or check boxes (any
number) with each option's description under it, **Other** with a field (typing picks it), and the preview of the
option focused or picked under the options, in monospace (`.agent-tool-output`). ↑ ↓ move from option to option
across the questions, Space picks or ticks, Enter picks and answers once every question has an answer (else goes on
to the next question without one), Esc declines (in a non-empty Other field it goes back to Other first). **Answer**
is offered only once every question has an answer. The grace period against a stray key holds as on a permission
card. An answered card folds to one line, in both views: "✓ Color: Blue · Tests: Unit, FX", "✗ Declined: …" or "·
Not answered, the turn ended: …".

**Waiting on you.** A question is a pending permission request in `TranscriptModel`, so everything that counts those
counts it: the sidebar's ! dot, Needs you, notifications, Go to Next Waiting, the working row's "Waiting on you" and
"↓ Waiting on you". `AgentSession.requestPermission` sends a question straight to the card: no kept rule or mode
answers it. `agent.permission.allow` and `.allowAlways` pass a question by; `agent.permission.reject` declines it.
Alt+↑ / Alt+↓ reach the card (its copy text is the questions and answers) and put the focus on a waiting card's first
option.

**Forms an agent asks for (elicitation).** ACP's `elicitation/create` (stable schema, form mode) is the same card.
`AcpJson.initializeParams` offers `clientCapabilities.elicitation.form`, not `url`: an agent that would open a page
still asks with a permission request (codex-acp: "MCP server requests to open a URL"). `AcpElicitation.parse` turns
`requestedSchema` into questions: a string with `enum` or `oneOf` is a pick among them, with no **Other** (only the
listed answers will do; Codex lists its own Other and an optional note field); a plain string, a number or an integer
is a field of its own (`AcpQuestions.Kind` TEXT, NUMBER, INTEGER, with `minLength`/`maxLength`/`pattern` or
`minimum`/`maximum`); a boolean is Yes or No; an array of `enum` or `anyOf` items is check boxes (`minItems`,
`maxItems`). A field the schema does not require may stay empty ("Optional."). Defaults are filled in. A short
`description` is the chip, a longer one follows the title. A field marked secret (`_meta.codex.isSecret`,
`writeOnly`) takes its answer in a password field, and the folded line, the dock's record, the copy text and the
chat log show `••••••` in its place (`AcpQuestions.withoutSecrets`, in `AdeTranscriptLog`). The form's `message`
is the dock row's text (the IDE panel's card shows it above the fields). `AcpClient` asks with a question request
(`isQuestion()` holds for one of a message alone too), and answers `{action: accept, content}` with each value in
its field's type (`AcpElicitation.result`), `decline` for **Decline**, or `cancel` when the turn ended first. A form
the agent withdraws (`$/cancel_request`: codex-acp does when a question times out) is answered `cancel` at once, and
its card closes; the card's own answer is then not sent. A form
it cannot show (a required field of an unknown type, more than 32 fields) is declined at once. Before, the client
refused the method, and codex-acp, seeing no `elicitation` capability, silently gave Codex's `request_user_input`
empty answers and cancelled MCP servers' forms.

**Log.** `TranscriptLog` writes a `question` line (its id, title and questions, redacted) and, when it is answered or
declined, an `answered` line (the answers, redacted, or `declined`). `AdeChatLogs.feed` pairs each question with the
next `answered` line of its id and shows the folded card; one with no answer shows "Not answered".

Tests: `AgentQuestionCardFxTest` (render, keys, both views, fold, waiting, Alt+↓, log round trip),
`ClaudeCodeAgentQuestionTest` (the recorded stream, the exact answer line written back, decline, cancel),
`ClaudeCliTest` (no ban on the chat path).

## Keyboard

The transcript is a focus stop. Page Up and Page Down scroll it. Ctrl+Home goes to the start and Ctrl+End to the end
(Cmd on macOS). After the user scrolls up, the transcript stops following its end. It follows again when they scroll
back to the end, press Ctrl+End, or send a prompt. The cards keep their own keys: a tool row's head and a thought
open with Enter or Space. A waiting request's buttons are in the decision dock, over the composer.

Alt+↑ and Alt+↓ move a keyboard place over the cards that have a menu (T11): from the screen's last or first card,
then card to card, scrolling each into view and marking it (`:cursor`); the scroll pane's accessible help reads the
card's text. The Menu key and Shift+F10 open the menu of the card it is on (`AdeTranscript.showCursorMenu`), else
the newest prompt's as before. Esc lets go.

Ctrl+Shift+↑ and Ctrl+Shift+↓ (⌘↑ / ⌘↓ on macOS, the terminal's prompt jumps, `TerminalKeys.isPreviousPrompt`)
step to the previous or next prompt card (`AdeTranscript.stepPrompt`): from the keyboard place when it is on a prompt,
else from the first card on screen; the prompt scrolls to the top and takes the keyboard place. **Previous Prompt**
and **Next Prompt** (`ade.transcript.previousPrompt` / `nextPrompt`, Session ▸ Go To and the palette) do the same. The
History pane takes the transcript to any prompt through `jumpToPrompt` ([ade-history.md](ade-history.md)).

The keymap's find key (`find.show`; Ctrl+F in CUA) anywhere in the window, the composer included (`AdeController.KEY_ALIASES`; ADE UI/UX review 2026-12-11, W6), or **Find in Transcript**
(`ade.transcript.find`, Session ▸ Plan and Turn), opens the IDE's find bar over its top right (`ConsoleFindBar.overTarget`; ADE review
2026-12-10, U16; FIND-01/02). It searches the entries' text, each entry's copy text one after another, and follows
what arrives while it is open. A match scrolls its entry into view and marks it (`.ade-find-hit`); the mark comes off
as the bar closes. **Search Sessions** (`ade.searchSessions`) searches every chat's transcript log instead: see "Transcript
log" in [ade-sessions.md](ade-sessions.md).

Every card with text has a right-click menu with Copy (MENU-05): a prompt (next to Rewind to here), a reply as its
markdown, a thought, a tool row's last title, a line and a failure. Copy is unavailable, with the reason, on a card
with no text yet. Copy Last Reply (`ade.transcript.copyLastReply`, in the command registry) copies the chat's
last reply from anywhere in the window.

## Chapters

An agent marks a new phase of its work with the `mark_chapter` tool (docs/ade-side-sessions.md, "Window tools";
G7 in docs/ade-ccd-gaps-2026-12-11.md). It becomes a `TranscriptEvent.Chapter`, drawn as a divider
(`AdeTranscriptEntry.Chapter`, `.ade-chapter`): a rule each side of its title and the time it was marked, which a
screen reader reads as "Chapter …". Chapters are written to the transcript log (`"type":"chapter"`), so a closed
session shows them and Search Sessions finds their titles.

The session header gets a **Chapters** button (`AdeChaptersButton`) once the transcript holds two chapters or more.
It lists them, numbered, oldest first; a row scrolls its divider to the top, and the transcript stops following its
end. The button follows the transcript it is given (`follow`): the focused side's header follows the live chat's
transcript, and a closed session's line over its transcript has its own button. The find bar is not affected.

## Compacted

When the agent compacts its context (H9 of docs/ade-harness-wants.md), the transcript gets a `TranscriptEvent.Compacted`
(trigger `auto` or `manual`, the tokens before, the time), drawn as a dashed divider (`AdeTranscriptEntry.Compacted`,
`.ade-compacted`): "Context compacted" (or "… with /compact"), the tokens before and the time, with a tooltip that
says the Decisions go with the next prompt. The update is Editora's `_editora_compacted` session update
(`AcpJson.COMPACTED_UPDATE`, `{"trigger", "preTokens"}`):

- **Claude Code.** The CLI's `system` message with subtype `compact_boundary` (`compact_metadata.trigger`,
  `pre_tokens`) is `ClaudeStream.Compacted`; `ClaudeCodeAgent` sends the update and asks the context usage again at
  once. Recorded with CLI 2.1.346 against `scripts/claude-cli-fixtures/fakeapi.py` (`compact.jsonl`: a turn, then
  `/compact`). `ClaudeTranscript` keeps the update, so a resumed chat shows the divider.
- **The Editora Agent.** `harness/Compaction` summing up old turns (automatic, or `/compact`) sends it before the
  context's count is reset.
- **The IDE panel** shows it as a line. The transcript log writes `"type":"compacted"`; Markdown export writes a
  line.

What happens next is the session's Decisions: docs/ade-sessions.md, "Decisions".

## How much shows

Three views (`SessionExtras.NORMAL`, `EVERY_STEP`, `SUMMARY`), chosen per session and kept in its record
(`transcriptView` in `sessions/index.json`): Session ▸ Plan and Turn ▸ **Transcript View Normal**, **Transcript View Every Step** or **Transcript View Summary**
(`ade.transcript.viewNormal`, `…viewEveryStep`, `…viewSummary`, toggles with a check mark), or **Next Transcript
View** in the palette (`ade.transcript.view`), which goes Normal → Every step → Summary → Normal.

- **Normal** is the transcript as it always was: each call a folded row that opens on a click.
- **Every step** opens every tool call (`AgentToolCard.setDetail`, as the IDE panel's Show Every Step does). Only the
  cards built now are touched; a card built later opens as it is built.
- **Summary** folds each run of tool steps between two messages (tool calls, and an agent's tool lines) into one
  line, "▸ N steps" (`AdeTranscriptEntry.Steps`, `.ade-steps`). A click, Enter or Space opens the run under its line
  ("▾ N steps"), and again folds it. Find opens a folded run to show a match in it.

**How a switch stays cheap.** The flow is fed from a JavaFX `FilteredList` over the entries. Each step knows its run
(`AdeTranscriptEntry.steps`) as it is added, so the runs are plain data, kept whatever the view; their lines exist in
the entries in every view but only Summary shows them. A switch into or out of Summary sets the filter's predicate
once (one change to the flow), keeping the entry at the top where it was, or the end when the transcript follows it;
Normal ↔ Every step changes no entry at all. Nothing off screen is built. `AdeTranscriptViewFxTest` times five
switches on a 2,000-entry chat and counts the nodes they build (see the PR for the numbers).

## Export

Session ▸ Plan and Turn ▸ **Export Transcript…** (`ade.exportTranscript`) saves the shown session's transcript as a Markdown file
where the user picks (the file name is the title's words, `fix-the-parser.md`); **Copy Transcript as Markdown**
(`ade.copyTranscriptMarkdown`) puts the same text on the clipboard. Both read the session's transcript log
(`sessions/<id>.jsonl`), so they work for a closed session without starting its agent, and an export holds only what
the log holds: texts redacted as they were written. A live session's log is flushed first. The log is read and the
file written off the FX thread (`AdeTranscriptExport.SITE`).

`TranscriptMarkdown` makes the text: the title, a line saying when it was exported and that secrets were redacted;
each prompt ("### You") and reply ("### Agent") with its time; thoughts, tool calls (title, status, command, files,
output in a fence longer than any backtick run in it) and a plan's text as folded `<details>` blocks; a permission
asked, how a plan was answered, a turn's files, a side session's note and a plain line as one line each; chapters as
`##` headings; a proposal as a line with its brief folded. A tool call's later states are merged into its first
place. The log keeps no pictures, so the export has no picture links.

## Not done here

- **Header and composer.** The title, agent, model, mode, usage and context meter are window chrome, outside the
  transcript ([ade-sessions.md](ade-sessions.md#context-and-usage)).
- **Shared markdown wiring.** Clickable inline-code paths and code-block actions wait for the `Transcript`
  extraction out of `AgentPanel`.
- **Card changes from the design.** Fixed permission labels with chord chips and "Answered in the IDE window" need
  model events that do not exist yet: who answered. Those come with M3.
- **Recap buttons from Editora Agent.** Its own prompt does not yet ask it to end with an `editora:ask` offer.
- **Rewinding the agent's own context.** No ACP agent can (the Claude Code CLI does, through Editora's own method). The
  in-process Editora Agent could, because Editora holds its history.
- **The IDE panel** keeps its own plan checklist and wrap-up card (see above).
- **Step groups.** The panel folds quiet calls into one `AgentStepGroup` line. Here each call is its own row in the
  Normal view; the Summary view folds every run of steps (above), quiet or not.
- **Chapters after a resume.** A resumed agent replays its own history, which holds no chapters or proposal cards:
  the view shows them again only from the log (a closed session, or the next time the log is shown). The log keeps
  them either way.
- **Images in replies from files.** Replies keep `DATA_ONLY` (see [Images](#images)). A picture the agent sends as a
  file card (Claude Code Desktop's) is not drawn: the agent's pictures come as tool results.
