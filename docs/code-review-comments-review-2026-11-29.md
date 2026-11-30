# Code review comments review — 2026-11-29

Scope: everything new since `v0.29.0` in local code review (`review/**`, `ui/ReviewCoordinator`, the card, the Review
Comments tool window, comments in the editor and in diffs, findings, Fix with Agent, Copy Fix Prompt, dismissed
findings, viewed files, changes since your last review, file grouping, dependency order, generated files, the AI
walkthrough), GitHub pull request line comments (`github/PrThreads`, `PrViewed`, `PrReviewArgs`, `PrLineDraft`,
`ui/PrInlineReview`, `PrReviewPane`), and code intelligence in diffs (`ui/DiffCodeIntel`, `RevisionDocument`, the
intel parts of `DiffViewerPane`). Commits `2249105e8` … `296b9577f` (`feat(review)`, `fix(review)`, `feat(github)`,
`feat(diff)`). Reviewed at `origin/master` 66d88b5d0 (0.29.1-SNAPSHOT).

Out of scope, reviewed in parallel sessions: `com.editora.dap`, `com.editora.mcp`/`WindowMcpBridge`/the agent panel,
`com.editora.editor/**`, `editops`, `text`; plugins (reviewed 2026-11-28).

Method: the lead read the store, anchoring and coordinator; two parallel reviewers took GitHub line comments and diff
code intelligence (one compiled the pure `com.editora.github` classes against Jackson and probed the query shapes; the
other ran the real `DiffEngine`/`DiffLayout` from `target/classes`). The lead re-read the evidence for every High and
Medium. "Probe" = reproduced; "test" = a regression test fails without the fix (checked by reverting it); "code" = read
from code only. Line numbers are at 66d88b5d0.

**Sound:** the private `reviews.json` goes through the hardened store path (atomic write, `StoreSync`, write-protect on
a damaged file, flushed at quit). `ReviewThreads` is pure and keeps ids, order and stamps. An outdated thread keeps its
last known lines and is never re-anchored somewhere else on save (`reanchored` only moves a thread `locate` found).
Suggestions are refused on outdated lines. PR reply and review bodies go on stdin, never argv; `CommandLog` never logs
stdin; no token reaches a log. All `gh` calls run on daemon lanes and answer on FX. Submit refuses a double send and
keeps the body and drafts on failure. Revision documents are never written to disk (no temp files), and every loan is
closed (answer, failure, no session, 15 s timer). No listener is added per diff tab; nothing in diff intel runs per
mouse move, scroll or keystroke. The viewed-files paging (`a72bbf0f0`) is right.

## Fix first

Every finding is fixed in this pull request, each with a regression test, except 32 and 35, which are kept as they
are by design (the row says why). 36 needed no test of its own (it is 1's listener).

1. **1, 2, 3, 6**: the project file store. Threads were lost between windows, over a pull or branch switch, and over
   a file Git left conflict markers in. One design change: route `.editora/reviews.json` through the store machinery
   `reviews.json` already uses.
2. **4, 5**: GitHub drafts sent against the wrong head, or written where no Submit can reach them.
3. **7, 8, 9**: threads on the wrong lines after a narrow, a Save As or a rename.

## Findings

| # | Sev | Finding | Evidence | Verified | Status |
|---|---|---|---|---|---|
| 1 | **High** | **Two windows lose each other's project threads.** With threads kept in the project, each window's `ReviewStorage` kept its own copy of a repository's threads (`putIfAbsent` at first read, never re-read). Window B, loaded before window A added a thread, wrote its older list whole on its next change, deleting A's thread from the file. | `ui/ReviewStorage.java:178, 201-210, 226-229`; `ui/ReviewCoordinator.java:108` (one storage per window) | test | **Fixed**: one copy per app, `config/ProjectReviews` via `SharedConfig.projectReviews()`; every window is told of changes |
| 2 | **High** | **A project file changed on disk is written over.** A `git pull`, a branch switch or a teammate's commit changes `.editora/reviews.json`; the cached list never sees it, and the next comment writes the cache over the file, dropping every thread that came in. The private `reviews.json` merges in this case; the project file bypassed `StoreSync` (`ProjectReviewFile.write` was a plain atomic write). | `config/ProjectReviewFile.java:63-78`; `ui/ReviewStorage.java:209` | test | **Fixed**: writes go through `StoreSync` with a three-way merge; the baseline is the bytes of the first read; the merge comes back into memory |
| 3 | **High** | **An unreadable project file is replaced.** A merge that left conflict markers in `.editora/reviews.json` (a likely state for a committed, shared file) read as "no threads" (only a log line), and the next comment wrote a one-thread file over it. A file from a newer Editora was read with unknown fields dropped and written back. | `config/ProjectReviewFile.java:48-61` (`IOException` ⇒ `List.of()`) | test | **Fixed**: `readChecked` reports the problem and the schema; such a file is never written (checked again on the writer thread); the status says why; once readable, the comments made meanwhile are merged in |
| 4 | **High** | **PR drafts go out against a moved head.** Refresh re-pins the review to the new head commit but keeps drafts (and open diffs) numbered on the old one. Submit sends `commit_id=<new>` with the old `line`s: comments land on other lines, or GitHub refuses the whole review (422). The `draftsNeedPin` message itself tells the user to refresh. | `ui/GitHubCoordinator.java:891-910` (refresh), `:2130-2132` (submit); `ui/PrInlineReview.java:107-110` | code | **Fixed**: a refresh to a new head waits while drafts exist (`keepsForDrafts`), with `github.review.draftsOnOldHead` |
| 5 | **High** | **Drafts written into a closed review.** A PR file diff that outlives its review tab keeps the `State` in its hook: a comment there says "Draft saved", can never be submitted, and nothing asks about it on close. `openFileDiff`'s callback used `state(key)` (`computeIfAbsent`), so a diff landing after the tab closed made a state nothing removes. | `ui/PrInlineReview.java:87-89, 129-157`; `ui/GitHubCoordinator.java:1788` | test | **Fixed**: `closed()` detaches every diff's hook; the callback uses `existing(key)` |
| 6 | Med-high | **Two processes on one `reviews.json` keep only one side's threads.** `StoreMerge.keysFor` had no entry for `REVIEWS`, so a repository's thread list (and a thread's comments) was one opaque value: two Editora processes adding to one repository, or replying to one thread, kept only the later writer's list. | `config/StoreMerge.java:51-87` (no `REVIEWS` case); `config/migration/ConfigSchema.java:644` | test | **Fixed**: threads and comments are told apart by `id` |
| 7 | Med-high | **A narrowed buffer comments on the wrong lines, and Apply Suggestion edits the wrong lines.** `getContent()` is the whole file while the area holds only the region, so the area's paragraph numbers were used as file lines: a comment anchored on the file's first lines, markers were drawn off by the region's start, and Apply Suggestion replaced area text at whole-file line numbers (other lines, or an `IndexOutOfBoundsException`). A filtered log view had the same mismatch. | `ui/ReviewCoordinator.java:396-404` (capture), `:241-262` (markers), `:643-646` (apply), `:477-484` (caret) | test | **Fixed**: `lineBase`/`areaLines` map region lines to file lines; a filtered log takes no comment or suggestion |
| 8 | Medium | **Save As leaves the buffer on the original's threads.** `places` was never updated when a buffer was re-pointed: the copy showed the original's markers, and saving the copy re-anchored the original's threads against the copy's text and wrote that. | `ui/FileWorkflowHost.java:156-163` (no review call); `ui/ReviewCoordinator.java:147-152` | test | **Fixed**: `bufferPathChanged` looks the place up again |
| 9 | Medium | **A renamed file's threads are orphaned.** Rename or move in the Project tree re-keys bookmarks, notes, breakpoints and history, not review threads: they stay under the old path, out of sight, and the tool window opens a file that is gone. | `ui/WindowProjectActions.java:327-336` | test | **Fixed**: `pathRenamed` moves the threads of a file, or of a folder's files (`ReviewThreads.renamed`) |
| 10 | Medium | **Project-file writes can be lost at quit.** They ran on a private daemon executor that the quit never waited for, and a failed write was only logged. | `ui/ReviewStorage.java:180-184, 209` | code | **Fixed** with 2: the config writer flushes at quit, retries and reports |
| 11 | Medium | **PR review threads are not paged.** Only the first 100 threads (and 50 comments each) were read: on a big PR the rest never show, and a review sent from Editora seems to vanish once its drafts are cleared. `-F owner=`/`name=` typed a repository named `2048` or `null`. | `github/PrThreads.java:21-24, 52-55, 78-81`; `github/PrViewed.java:86-89` | probe + test | **Fixed**: `--paginate` with `$endCursor` and one `pageInfo`; pages parsed back to back; 100 comments; `-f` |
| 12 | Medium | **A failed PR reply loses its text.** The card closed before the call, and a failure said only "Could not send the reply". | `ui/PrInlineReview.java:277-282, 341` | test | **Fixed**: the text is kept per thread and shown in the card again; gh's reason is in the status |
| 13 | Medium | **Submit clears drafts written after it was sent.** `submitted()` cleared every draft, including one added or edited while the review was on its way. | `ui/PrInlineReview.java:212-216`; `ui/GitHubCoordinator.java:2137` | test | **Fixed**: only the drafts sent are removed |
| 14 | Medium | **Diff intel: a folded run of unchanged lines is taken for a line of the file.** Side by side, the "N unchanged lines" row carries its first hidden line's number; Show Hover there asked about that line at the marker's column, and Go to Definition opened the file there. | `diff/DiffLayout.java:177-180`; `ui/DiffViewerPane.java:252-262` | probe + test | **Fixed**: fold rows map to no line |
| 15 | Medium | **Diff intel: a column on a row compared ignoring whitespace is used as-is.** An unchanged row shows each side's own spelling (the unified view the revision's), so the caret column landed on another token of the file's line. | `diff/DiffModels.java:44-46`; `ui/DiffViewerPane.java:241-262` | probe + test | **Fixed**: `mapColumn` maps by non-whitespace characters |
| 16 | Medium | **Diff intel: a stale diff answers for another line.** The file side is the buffer's text when the diff was made; after an edit in the buffer, hover and "from the file" used the diff's line numbers on the edited buffer. | `ui/DiffCodeIntel.java:112-121, 236-245` | test | **Fixed**: when the caret's line differs from the buffer's, the status says to refresh the diff and nothing is asked |
| 17 | Medium | **Diff intel: two diffs of one file share one revision document.** The document name depended only on the file, so a loan held for one revision was shared by a question about another: the server answered from the first revision's text. | `ui/RevisionDocument.java:44-51`; `lsp/LspManager.java:1700-1705` | test | **Fixed**: the name carries a digest of the text |
| 18 | Medium | **Big PRs: every viewed tick re-read every page.** Each mark was followed by a full `--paginate` read (15 pages for 1,500 files) on the mutation lane, ahead of a Submit. Local review tabs copied the repository's whole viewed map once per file per refresh (O(n²)). | `ui/GitHubCoordinator.java:970-985`; `config/SharedConfig.java:1623-1625` | code | **Fixed**: the mark shows at once (`State.withMark`), one read after the last of a run; `reviewViewed` returns a view |
| 19 | Medium | **Closed PR diff panes stay in the review's state.** Open All on a 1,000-file PR kept every pane reachable, each refreshed on every draft and threads read. | `ui/PrInlineReview.java:130, 160-161` | test | **Fixed**: a disposed pane leaves the state (`LineHook.disposed`) |
| 20 | Medium | **Outdated PR threads cannot be read.** GitHub gives them `line: null`; they are counted in the summary but placed on no line, so they cannot be read, answered or resolved in Editora. | `github/PrThreads.java:155-160`; `ui/PrInlineReview.java:136` | probe | **Fixed**: the review tab lists them, with where they were, to read, answer and resolve (`unplaced`, `unplacedCard`) |
| 21 | Medium | **A range across two hunks is sent as one comment.** In a PR patch diff the hunks sit back to back; a selection from one into the next gives `start_line`/`line` in different hunks, which GitHub refuses with the whole review. | `ui/DiffViewerPane.java:2645-2660`; `ui/DiffCoordinator.java:895-896` | probe | **Fixed**: the range stays in the hunk of its last line (`hunkLines`; a fold row is no break) |
| 22 | Low-med | **A viewed answer rebuilds the whole PR tab.** `setViewed` re-renders the description and replaces the focused CheckBox, so the keyboard loses its place after each tick. | `ui/PrReviewPane.java:143-146, 233-256` | code | **Fixed**: the box that had the keyboard gets it back after the rebuild |
| 23 | Low | **A timed-out POST may have landed.** A review or reply killed at the 120 s timeout is shown as a plain failure and invites a resend, which can post twice. | `github/GitHubService.java:59` | code | **Fixed**: a timed-out reply or review says it may have been sent and reads the threads again; the text and drafts stay |
| 24 | Low | **Shutdown kills an in-flight submit.** `runningMutations` counts only `gh pr checkout`. The close sweep asks first, since the drafts are unsent. | `github/GitHubService.java:1400-1407` | code | **Fixed**: every gh call on the mutation lane counts, so a window closing lets it finish |
| 25 | Low | **Thread reads, resolve and viewed failures drop gh's reason**, so rate limits, SSO and offline look alike; a failed `loadViewed` is silent. | `ui/PrInlineReview.java:123, 358`; `ui/GitHubCoordinator.java:956-960` | code | **Fixed**: every failure carries gh's reason (`withReason`); a failed viewed read is said |
| 26 | Low | **Thread marks of an unpinned tab may be misplaced**: the head moved while the tab loaded, and the marks use the new head's lines. | `ui/GitHubCoordinator.java:825-829` | code | **Fixed**: an unpinned tab marks no thread on a line and lists them all in the tab |
| 27 | Low | **PR drafts live in memory only**: a crash loses them (a normal quit asks). | `ui/PrInlineReview.java` class Javadoc | code | **Fixed**: drafts are kept per pull request in `reviews.json` (schema 3, `prDrafts`); on their head they come back as drafts, on another they are shown and never sent; closing the tab (asked first) forgets them |
| 28 | Low | **`goTo` knows the revision document only by normalized path**: a server that answers with a symlink-resolved or re-cased URI (`/private/var`) makes Editora open the phantom file. | `ui/DiffCodeIntel.java:167, 181-186` | code | **Fixed**: a revision name (it carries the text's digest) is the same document however its folder is spelled; a revision document is never opened as a file |
| 29 | Low | **The revision name breaks meaningful suffixes**: `foo_test.go`, `x_windows.go`, `index.d.ts` lose what the suffix means to their server. | `ui/RevisionDocument.java:44-45` | code | **Fixed**: the mark goes before `.d.ts` and before Go's `_test`, GOOS and GOARCH tokens |
| 30 | Low | **The "revision" side is not always a revision**: compare with a file, the clipboard or a deployed copy lends that text as a sibling of the local file. | `ui/DiffCoordinator.java:1031-1072, 1298-1308` | code | **Fixed**: only a Git blob of the file is lent as its revision (`RevisionSide`) |
| 31 | Low | **Cold start and LSP off**: the first revision request in a cold project opens a background tab and says "not running"; with LSP off it opens a tab too. | `ui/DiffCodeIntel.java:200-204`; `ui/WindowCommandRegistrar.java:2841-2844` | code | **Fixed**: with LSP off it says so and opens nothing; just opened, it says the server is starting |
| 32 | Low | **Each revision request sends the whole revision** (didOpen/didClose up to the large-source limit), and gopls flags duplicate declarations on the real file for the length of the loan. | `ui/RevisionDocument.java:22-24` | code | No change, by design: `didOpen` takes the whole text, the loan is only made on a command, and keeping it open longer would keep gopls's duplicate-declaration diagnostics on the real file longer |
| 33 | Low | **Build-error capture runs before the revision filter**: a Java debug build during a loan can record "already defined" for the phantom file. | `lsp/LspDiagnostics.java:210-212`; `ui/LspCoordinator.java:1657` | code | **Fixed**: build-error capture skips revision documents (`LspManager.isRevisionDocument`) |
| 34 | Low | **Hover requests have no deadline** after the loan closes; a late answer still shows. | `lsp/LspAssists.java:354` | code | **Fixed**: an answer after the loan ended shows nothing and moves no caret |
| 35 | Low | **A new comment is anchored on unsaved text.** The anchor is captured from the buffer, not the disk; a buffer then closed without saving leaves a thread whose text was never on disk (it reads as outdated). | `ui/ReviewCoordinator.java:403-404` | code | No change, by design: a comment is anchored on the text you see, as a note is; closed unsaved, the thread reads as outdated and keeps its comments |
| 36 | Low | **Markers of other windows were stale** until their next change (private store). | `ui/ReviewCoordinator.java:343-356` | code | **Fixed** with 1: every window is told |
| 37 | Low | **Save and open re-locate every thread with its own line scan** (`lineStarts` per thread): O(threads × text) on the FX thread at save. | `review/ReviewAnchors.java:49-66` | code | **Fixed**: one line index per text (`ReviewAnchors.Lines`) for every thread |
| 38 | Low | **The viewed map is never pruned**: every file ever marked in every repository stays in `reviews.json`. | `config/SharedConfig.java:1628-1642` | code | **Fixed**: at most 5,000 marks per repository, the oldest go first |
| 39 | Low | **The fix prompt fences lines with three backticks**, which a line containing three backticks breaks. | `review/ReviewText.java:171-175` | code | **Fixed**: the fence is longer than any backtick run in the lines (`AgentPromptBlocks.fence`) |
| 40 | Low | **The project file is written owner-only (0600)** by the atomic writer's temp file. Git tracks only the executable bit, so commits are unaffected; a shared folder is not. | `config/ConfigWriter.java:581` | code | **Fixed**: the file keeps its mode across writes; a new one is rw-r--r-- |

## Not reviewed here

- `NoteAnchors.relocate` (in `editor/notes`, the core editor review's area): how a one-line anchor such as `}` is
  found again when its own line is gone and the same text is nearby decides whether a thread moves to the wrong line.
  Worth a look there.
- Real language servers on revision documents: run afterwards, see below. gopls and rust-analyzer are still only
  reasoned (neither was installed on the machine the probe ran on).

## Revision documents against real servers (follow-up, 2026-11-29)

`RevisionDocumentServersProbeFxTest` (opt-in: `-Dgroups=probe -Dlsp.probe=true`) opens a small project's file as an
editor does, lends a revision of it the way `DiffCodeIntel` does, and asks hover and Go to Definition on a line only
the revision has: on a name the revision declares and on one another file of the project declares. It then checks that
the file's own diagnostics are clean once the loan ends.

| Server | Before | After |
|---|---|---|
| Pyright 1.1 | Hover, both definitions, clean diagnostics | Unchanged |
| typescript-language-server 5 | Hover, both definitions, clean diagnostics (a definition asked while the server still initialises its project stops at the revision's import) | Unchanged |
| jdtls 1.63, trusted folder | Hover on the revision's own `helper()` showed the class `demo.App` of the **file**; its definition was empty; the definition into `Util.java` worked | Hover shows `int demo.App.helper()`; the definition goes to the revision's line |
| jdtls 1.63, untrusted folder (imports off) | `didOpen` fails with `NoSuchFileException` (jdtls reads a non-project file from disk): no answers | Unchanged, by design: in an untrusted folder jdtls sees each file alone; the guide says so |
| gopls, rust-analyzer | Not installed here | Not run |

Two causes in jdtls, both fixed in `RevisionDocument`/`DiffCodeIntel`:

1. The revision declares the file's own type again (`class App` in `App__editora_revision_….java`), and jdtls resolves
   the name to the file's type. The revision's declaration is now lent as a name of the same length (`Ap$`), so no line
   or column moves (`lentText`); the hover shows the name back and a link to the revision document as text
   (`shownHover`).
2. jdtls finds the revision's own declaration but gives no location for it, since the document is not on disk. When a
   definition comes back empty, the revision's outline (`documentSymbol`, which jdtls answers for it) gives the place
   (`declaredIn`).

Tests: `RevisionDocumentTest` (the stand-in, the hover, the outline lookup), `DiffCodeIntelRevisionFxTest` (the lent
text, the outline fallback), and the probe; each fails without its fix.

## Test gaps closed

Each fixed finding has a test that fails without its fix: `ReviewCoordinatorFxTest` (1, 2, 3, 7, 8, 9, 40),
`ReviewStoreTest` (6, 18, 38), `StoreMergeSchemasTest` (6), `ReviewThreadsTest`/`ReviewKeysTest` (9),
`ReviewAnchorsTest` (37), `ReviewTextTest` (39), `PrInlineReviewFxTest` (5, 12, 13, 19, 20, 23, 25, 26, 27),
`PrReviewPaneFxTest` (22), `GitHubMutationAtCloseFxTest` (24), `GitHubUiDecisionsTest` (4), `PrInlineCallsTest`
(11), `PrViewedTest` (18), `DiffCodeIntelFxTest` (14), `DiffCodeIntelRevisionFxTest` (30, 31, 34),
`RevisionDocumentTest` (15, 16, 17, 21, 28, 29, 33).

The submit's timeout path (23) is covered by the reply's: the review form calls the same `timedOut` branch with no
fake of `gh pr review` to drive it.
