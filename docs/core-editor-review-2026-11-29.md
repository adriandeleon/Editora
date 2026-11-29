# Core editor review — 2026-11-29

Scope: the core editor before the release after v0.29.0. That is `editor/**` (all 18 sub-packages, with `debug` for
rendering only), `editops`, `text`, `search` (find and replace), `ui/EditingCoordinator.java` and the editor parts of
`MainController`. It also covers the save path those reach (`io/`, `ui/FileWorkflowCoordinator`, `ui/Save*`), the
actions on save, and the Vim hooks as they behave with Vim **off**. Reviewed at `origin/master` 66d88b5d0
(0.29.1-SNAPSHOT) against tag `v0.29.0`. The DAP/debugger, MCP/agent and code review areas are reviewed in their own
sessions, and Vim's own behaviour was not reviewed.

Method: the changes since v0.29.0 came first, then the paths a user hits on every keystroke. Five parallel reviewers
each took one angle:
- whether the "pure" refactors drifted;
- data loss;
- editing correctness;
- highlighting, spell check, Markdown and Find/Replace;
- Vim off, performance on the typing path, FX threading and nulls.

Their probes were compiled against `target/classes`; the headless FX ones drive a real `EditorBuffer` on the Glass
platform. A lead pass re-read the evidence for every High and Medium finding and the fixes. "Probe" means
reproduced, "code" means read from the code only.

**What changed since v0.29.0 is sound.** The changes in these paths are about 8k lines. Most of them are three
refactors, and they were checked mechanically:
- **The `EditorBuffer` split (e50d6c4b2).** All 926 old members have an equivalent body after the move. The
  constructor still runs `wiring.install()`, then `scrollSync`, then `installOverlays()`, in the old order, and the
  98 initialised fields keep their order. No helper caches the area, path or language, and none passes a bare
  `this` where the buffer is expected. All 243 forwarders keep their arguments in order.
- **Imports instead of fully qualified names (a4227d935).** Outside import lines, 1,262 main files are identical.
  No new import shadows a same-package type.
- **The Error Prone fixes (f150b8810).** They change no behaviour.

The typing path gained only the Vim `enabled()` check, three getters per key. Incremental highlighting was fuzzed
with 1,200 random edit sessions over EEx, HEEx, `~H` sigils and Java. They gave the same styles as a full
re-tokenize. Zero-width regex matches, the regex time budget, encodings, BOMs, line endings, dirty tracking, reload
and the atomic write all hold. Most findings below were already in v0.29.0.

## Fix first

1. **1**: the HTML export can leak any local file a Markdown document names.
2. **2, 3, 4, 5**: lost undo grouping, unasked saves and corrupted regions.
3. **6–12**: editing and replace behaviour users will hit.

## Findings

| # | Sev | Finding | Evidence | Verified |
|---|---|---|---|---|
| 1 | **High** | **Export to HTML embeds any local file as a base64 "image".** `embedImages` embeds whatever `fetchForExport` reads: any regular file up to 32 MB, by relative path, absolute path or `file:` URI. `mediaType` falls back to `image/png` for bytes it does not recognise. So `![x](../../.ssh/id_ed25519)` in a cloned README writes the private key into the exported page, which the user then shares. Embedding is on by default (`htmlExportEmbedImages`). DOCX, ODT and PDF decode the image first and drop anything that is not one. | `editor/markdown/MarkdownHtmlExport.java:206-243`; `PreviewImageLoader.java:421-447` | probe |
| 2 | **High** | **Turning Vim off while a multi-caret insert is open leaves an undo span open for the rest of the buffer's life.** The off branch of `settingsChanged` resets the engine but never closes `caretsSpan`. `CompletionUndoManager.beginSpan` then joins every later edit, completion spans included, into that one entry. A non-Vim user's single Ctrl+Z then wipes everything typed since. Switching tabs while Vim is on drops the host the same way, without closing the span. | `ui/VimSupport.java:349-381, 680-719` | probe |
| 3 | Med-high | **Typing during the actions on save is folded into one undo step and saved unasked.** The format step drops its own edits when the user typed, but `saveIfActionsChanged`/`saveIfChanged` still see "content ≠ saved and dirty". They then fold up to three undo steps back to `saved`, and those are the *user's* steps. After that they save the half-typed text, and the next real Ctrl+S skips the actions. This covers Java (clean-up, organize, format) and JS/TS (organize, ESLint fix, format). The Javadoc says "and nothing else did". Python's format on save checks this correctly. | `ui/LspCoordinator.java:4495-4507`; `ui/JsFormatCoordinator.java:273-285`; `ui/SaveActionUndo.java:28-55` | probe (fold) + code |
| 4 | Medium | **A format reply that lands after the buffer was narrowed is applied with whole-document positions to the region.** The reply guards compare `getContent()`, the whole text, which narrowing does not change. `applyLspEdits` then places the edits on the narrowed area, so the region is silently corrupted. Narrowing is refused only when the request is made. Workspace edits already refuse a narrowed buffer (`LspWorkspaceEdits.java:893`); this direct path does not. | `editor/BufferLsp.java:294-299`; `ui/LspCoordinator.java:4436-4441, 5436`; `ui/JsFormatCoordinator.java:262-268` | code |
| 5 | Medium | **The block caret stays after Vim is turned off if no key reached the editor while Vim was on.** `refreshIndicators` styles the active area even when no host is attached, but the off branch clears the style only through `host.area`. Every window keeps a 60%-opacity block caret and `:vim-normal` until restart. `VimModeFxTest` types `l` first, so it misses this. | `ui/VimSupport.java:683-687, 721-741` | probe |
| 6 | Medium | **Overlapping multi-caret selections are never merged.** The fork's manager merges only carets on the same spot. With carets at 0 and 2 in `abcdefgh`, Shift+Right ×3 gives `0-3` and `2-5`. Typing `X` then gives `Xdefgh` (VS Code: `Xfgh`), and Backspace leaves `defgh`. Tab over overlapping selections leaves a line unindented (`MultiTab` keeps the first overlapping edit). | `editor/MultiCarets.java:442-458`; `editops/MultiTab.java:83-93` | probe |
| 7 | Medium | **Ctrl/Cmd+D after wrapping round never reaches occurrences between the start and the first selection.** It searches from the furthest selection end, and after wrapping it checks only whether the *first* match is taken. With `x1 x2 x3 x4` and the `x` of `x3` selected, four presses select x3, x4, x1, then stop. x2 is never reached. `skipOccurrence` already uses `CaretPlans.nextOccurrence`, which skips every taken range. | `editor/MultiCarets.java:127-171` | probe |
| 8 | Medium | **Enter after a `* operand` continuation line in code starts a fake comment line.** `CommentContinuation.BODY` matches `        * h` with no check that a block comment is open. Breaking before the operator is Google Java Style, so `int a = w⏎        * h|` + Enter gives a `* ` line. | `editops/CommentContinuation.java:32, 58-61`; `editops/Indenter.java:345` | probe |
| 9 | Medium | **A Rust lifetime quote auto-pairs.** Typing `'` in `fn f<|>` gives `fn f<'|'>`, and `&'` gives `&''`, so `&'static'`. Rust has no quote rule of its own, and VS Code's Rust configuration does not auto-close `'`. | `editops/AutoClose.java:94-113` | probe |
| 10 | Medium | **Query Replace offers the wrong match after a skip when the query can overlap itself.** `nextIn` scans a literal from one character before the offset, even without whole-word, which moves the non-overlapping alignment. For `aaaaa` with `aa`, `n` then offers `[3,5]` where the Find bar and `next()` give `[2,4]`. For `      x`, collapsing `"  "` → `" "`, `y` after `n` replaces the wrong pair. | `editor/search/QueryReplace.java:170-180`; used by `ui/EditingCoordinator.java:1711` | probe |
| 11 | Medium | **In regex mode `\n` and `\t` in the replacement come out as the letters `n` and `t`.** The replacement goes straight to `Matcher.appendReplacement`, where `\x` means a literal `x`. Find `, `, replace `,\n`, Replace All gives `,n` everywhere. VS Code, IntelliJ and Sublime insert a newline. The same applies to Replace in Files and Query Replace. | `ui/FindReplaceBar.java:1026, 1195`; `editor/search/QueryReplace.java:214, 335`; `search/MultiFileSearch.java:128` | code |
| 12 | Low | **A listener is added on every show of every popup, whatever the Vim setting.** `VimTextFields.watch` adds a `sceneProperty` listener each time a window enters `Window.getWindows()`, and every show of the completion, hover or context popup does that again. After 500 shows the popup holds 500 listeners. It holds no windows, so this is slow growth rather than a leak of scenes. | `ui/VimTextFields.java:272-282` | probe |
| 13 | Low | **Turning Vim off keeps a pending mapping's timeout and the which-key card.** `VimEngine.reset` leaves `mapPending`/`mapWait`, so a leader mapping can still fire up to `timeoutlen` after Vim goes off. | `vim/VimEngine.java:196-203, 374-382` | code |
| 14 | Low | **The project-level trim-trailing-whitespace setting strips Markdown hard breaks on save, and the tab still shows them.** `ProjectScope` applies `editor.trimTrailingWhitespace` to every language. The buffer's baseline is the untrimmed text, so `line··` is saved as `line` but stays `line··` on screen until reopened. | `ui/ProjectScope.java:439-455`; `editorconfig/EditorConfigTransform.java:34-36` | code |
| 15 | Low | **`insert_final_newline = false` deletes every trailing blank line, not just the final newline.** `"a\n\n\n"` is saved as `"a"`. | `editorconfig/EditorConfigTransform.java:41-47` | code |
| 16 | Low | **Format Document drops edits it cannot place, silently.** In lenient mode an overlapping edit, or an insert listed after a replace at its start, is skipped and the rest are applied. A half-formatted file is then reported as "formatted". Workspace edits use the strict path. | `editor/lsp/LspEditPlacement.java:58-72`; `editor/BufferLsp.java:290-292` | code |
| 17 | Low | **The app-wide undo budget silently empties other tabs' history.** The budget is 64M chars shared by all buffers. Two reformats of a ~15 MB file cut every other tab to one step, with no notice. At the history horizon `perform` can also undo part of a group whose oldest entry was evicted. | `editor/undo/UndoQueueBudget.java:255-272`; `CompletionUndoManager.java:262-267` | code |
| 18 | Low | **Exported HTML keeps raw `<meta http-equiv="refresh">`, `<iframe>` and `javascript:` hrefs from inline HTML.** The CSP stops scripts, but not a refresh redirect or frames. Markdown links themselves are sanitized. | `editor/markdown/MarkdownHtmlExport.java:57` | probe |
| 19 | Low | **Overtyping steps over an opening quote the user did not auto-insert.** `foo(|"bar")` + `"` steps over the quote instead of inserting one. | `editops/AutoClose.java:68-69` | probe |
| 20 | Low | **A rectangle edge that splits a surrogate pair adds a phantom space.** `a😀bc` with columns [2,3) replaced by `X` gives `a Xbc`. | `editops/Rectangle.java:148-150` | probe |
| 21 | Low | **Loose ordered lists are not renumbered.** Enter after `1. a` in `1. a⏎⏎2. b⏎⏎3. c` stops at the blank line, so two items read `2.`. | `markdown/MarkdownLines.java:368-405, 592` | probe |
| 22 | Low | **The Bold toggle mangles a selection that half-overlaps existing bold.** `**hel[lo** wor]ld` becomes `**hel**lo** wor**ld`. | `MarkdownInline.toggle` | probe |
| 23 | Low | **EEx gaps:** `<%!-- … --%>` is not coloured as a comment in `.html.eex`/`.leex`, because the upstream grammar predates it (HEEx is fine). Spell check flags Elixir names on the continuation lines of a multi-line `<%= … %>`, and ERB has the same gap. The first HEEx grammar load logs six tm4e WARNINGs that `QUIET_LOGGERS` does not cover. `x.txt.eex` gets `html-template`, by the `.erb`/`.j2` design. | `highlight/GrammarRegistry.java:53`; `spell/SpellMode.java:355` | probe |
| 24 | Low | **Case-insensitive `ß`/`SS` differs by mode.** `strasse` finds two matches in `Straße STRASSE` literally, but one with regex. | `text/SearchMatcher.java` | probe |
| 25 | Low | **Single-caret assists stand down with extra carets.** With several carets, Enter gets no indent, `(` doesn't pair and closers don't de-indent. This is by design; worth a line in the guide. | `editor/BufferTyping.java:306, 752` | probe |
| 26 | Low | **Vim reads `.vimrc` on the FX thread** (`Files.exists`/`getLastModifiedTime` per tab switch, `readString` on change). This happens with Vim on only, and breaks PERF-01 in spirit. | `ui/VimSupport.java:509-584` | code |
| 27 | Low | **The perf fixtures are generated from `EditorBuffer.java`, which the split halved.** `PerfBudgetFxTest.openJava` and `PerfProbe` (`find`, `open`, `hl-top`) repeat that file, which went from 6,716 to 3,757 lines with different content. `perf-ab.sh` is still like-for-like, because both sides read the new tree's file, but a step in the nightly trend at e50d6c4b2 is not a code change. | `src/test/java/com/editora/ui/PerfBudgetFxTest.java:459`; `src/perf/java/com/editora/ui/PerfProbe.java:402, 571, 811` | code |

### Found in passing, outside this review's scope

- **Vim `:s///c` (alpha, Vim on only), High for its users.** The question survives a tab switch: `attach()` and
  `reset()` never clear `confirm`, and `SubstituteConfirm.replace` does not check `editable()`. The next keys in
  another tab replace text at the first tab's offsets, in a read-only document too. When the line changes under the
  question, `y` also replaces the original offsets rather than `m.start()/m.end()`. Evidence:
  `vim/VimEngine.java:183-233`, `vim/SubstituteConfirm.java:158-170`, `ui/VimSupport.java:701-718`. Probe:
  `SubstConfirmProbe`. This was left for a Vim pass.
- `FindReplaceBar.SEARCH_POOL` is one thread for every window, so a long Replace All in one window holds up Find in
  the others.

## Vim off is a no-op: verdict

With Vim never turned on, the hooks are inert:
- The `ModalKeys` dispatcher layer returns at `enabled()`.
- The text-field scene filters return without consuming.
- The focus listeners return early.
- No per-tab listener is added.
- Escape, Ctrl-[ and list type-ahead go the v0.29.0 route.

The one cost that exists whatever the setting is the popup listener growth (12). Turning Vim **on and then off** did
not restore everything: findings 2, 5 and 13. All three are fixed here, along with 12.

## Fixed in this pass

Findings 1–11, each with a regression test that fails before the fix:

1. Export embeds only bytes that sniff as PNG, JPEG, GIF, WebP, BMP or SVG. Anything else keeps its address
   (`MarkdownHtmlExportOptionsTest`).
2. and 5. Vim off (and a tab switch with Vim on) closes the carets' undo span and clears the block caret on whichever
   area wears it (`VimModeFxTest`).
3. The actions on save count the document version. Any edit other than an action's own leaves the history and the
   file alone, and the next Ctrl+S saves normally (`LspCoordinatorCommandsFxTest`, `SaveActionRunFxTest`).
4. `applyLspEdits` refuses a narrowed buffer, as workspace edits already did (`BufferLspNarrowedFxTest`).
6. Selections that overlap after a selecting move merge into one, keeping the primary's direction
   (`MultiCaretExtrasFxTest`).
7. Ctrl/Cmd+D uses `CaretPlans.nextOccurrence` (`MultiCaretExtrasFxTest`).
8. ` * ` continues only when the lines above open a block comment (`CommentContinuationTest`).
9. Rust never pairs `'` (`AutoCloseTest`).
10. `nextIn` starts a literal search at the offset unless whole-word needs the character before
    (`QueryReplaceTest`).
11. Regex replacements read `\n` and `\t` as a newline and a tab in the Find bar, Query Replace and Replace in Files
    (`FindReplaceBarFxTest`, `MultiFileSearchTest`, `QueryReplaceTest`).

Then, at adl's request, the rest:

12. A window is watched once, however often it is shown (`VimTextFields.firstWatch`; `VimModeFxTest`).
13. `VimEngine.reset` and `attach` drop a half-typed mapping, its timeout and any `:s///c` question. Vim off also
    takes down the which-key card (`VimEngineTest`).
14. The project's trim-on-save leaves Markdown alone, so hard breaks are kept. An `.editorconfig` rule for `*.md`
    still applies (`ProjectScopeFxTest`).
15. **Retracted.** EditorConfig's `insert_final_newline = false` is meant to "ensure it doesn't" end with a newline.
    Removing only one of `"a\n\n\n"`'s newlines would leave it ending with one, so removing them all is the spec's
    behaviour. No change.
16. Format Document says how many edits it had to skip (`status.lsp.formattedSkipped`, all six catalogs;
    `LspCoordinatorCommandsFxTest`), instead of "formatted" over a half-formatted file. Part of the finding was
    wrong. An insert listed *before* a replace at its start already applied, because the sort is stable and keeps
    the array order the spec asks for. One listed after it is ambiguous, and the strict path refuses it on purpose
    (`LspEditsAtomicFxTest`). So the placement order is unchanged.
17. The shared undo budget takes from a document holding more than its fair share first (the budget over the number
    of documents), LRU among those. A grouped edit cut by the history limit is no longer half undone: the half is put
    back and Undo reports nothing to undo (`UndoQueueBudgetTest`, `CompletionUndoHorizonFxTest`). One assertion of
    `theLeastRecentlyEditedDocumentGivesUpItsOldestEntriesFirst` changed with this, on purpose: the active document,
    at 900 of 1000, now gives up its own oldest step instead of taking the idle one down to one.
18. The export's policy adds `frame-src 'none'; form-action 'none'`. Raw `<meta>` tags and `javascript:`/`vbscript:`
    attribute URLs are defused in the rendered body (`MarkdownHtmlExportTest`).
19. A quote steps over the next one only when an odd number of unescaped quotes precede the caret on its line, that
    is, when it closes the string being typed (`AutoCloseTest`).
20. A rectangle's left edge pads only past the line's end, never after a split surrogate pair (`RectangleTest`).
21. Ordered lists keep their run across blank lines to a sibling item or an item's own indented paragraph. Enter, the
    renumber after a move and the lazy-numbering check all see a loose list as one (`MarkdownLinesTest`).
22. A selection holding one end of an existing bold or italic run extends the run over it (`MarkdownInlineTest`).
23. EEx's grammar gains a `<%!-- … --%>` comment rule (noted in `NOTICE`; `ElixirTemplatesGrammarTest`). The HTML
    spell scan skips template tags that span lines (`<% %>`, `{{ }}`, `{% %}`) with a linear scan (`SpellModeTest`).
    tm4e's registry and rule-factory loggers report errors only (`GrammarRegistryTest`). `x.txt.eex` as an HTML
    template is left as it is: it matches `.erb` and `.j2`.
24. A combining mark, and a letter past the BMP, count as word characters for whole word, literally and by regex
    (`SearchMatcherTest`). The `ß`/`SS` difference between the modes stays. Literal search uses full case folding,
    and Java's regex can't, so each mode is consistent with itself and its replace.
25. The guide's Multiple cursors section says what stands aside with more than one caret, and that overlapping
    selections merge.
26. The vimrc's stamp, its text and the files it `source`s are read off the FX thread and applied on it, with a
    newer-read guard (`VimModeFxTest`). A `:source` or `:r` typed at the command line still reads where it runs.
27. The perf budgets and the A/B probe repeat a frozen copy of v0.29.0's `EditorBuffer.java`
    (`src/perf/fixtures/`), so refactors no longer shift the series. `perf-ab.sh` passes it as `-Dprobe.fixture`
    (`PerfFixtureTest`, a guard).

The two found in passing are fixed too:
- **Vim `:s///c`:** the question goes with its document on `attach`. `replace` refuses a read-only document, finds
  the match where it now is, and stops when the line is gone (`VimEngineTest`).
- **`SEARCH_POOL`:** each window's Find bar has its own thread, still serial within the bar
  (`FindReplaceBarFxTest`).

## Decisions for adl

- **Rust `'` (9):** no pairing at all, as in VS Code, was chosen. A finer rule (pair after `=`/`(`/space, not after
  `<`/`&`/an identifier) is possible if char literals matter more.
- **Regex `\n` (11):** VS Code's rule was chosen: `\n` and `\t` only, other `\x` as Java has it (`\\`, `\$`). This is
  documented in the guide.
- **Undo budget (17):** fair share first was chosen over pure LRU; LRU alone let one document's reformats empty
  every other tab's history.
- **Loose lists (21):** blank lines continue a list only to a sibling item of the same kind or an indented
  continuation line, as CommonMark reads it.
