# Editora — TODO / Roadmap

A backlog of planned features and improvements. Unordered within each section.

## Native Image experiment

- [x] Isolate the StaticFX profile and add a shared real-editor stress/benchmark probe.
- [x] Offer a separately labelled, best-effort Linux x64 Native Image release tarball with a
      bounded actual-application smoke test and separate user settings.
- [ ] Investigate the measured native tokenization/input-tail regressions and intermittent desktop probe stalls.
- [ ] Complete native desktop, peripheral-feature and long-session qualification before considering
      default distribution; see [the measured experiment](docs/native-image-staticfx.md).
- [ ] Resolve the dynamic Java-plugin closed-world incompatibility only through a separate design,
      if a native product is pursued.

## GitLab integration (alpha, 2026-12-01)

- [x] GitLab through `glab`, sharing the GitHub integration (`Forge`, `ForgeCli`, `ForgeReview`): merge requests,
      issues, pipelines, review tab with line comments and discussions, checks, logs, create, Settings, Doctor.
      See [the GitHub subsystem](docs/subsystems/github.md#gitlab-glab-an-alpha--the-same-integration-for-a-second-forge).
- [ ] Native review of the generated de/es/fr/it/nl/pl/pt GitLab texts.
- [ ] Instances on a non-default port or under a sub-path (`example.com/gitlab/`): reviews address `:fullpath`.
- [ ] A per-host `glab` command in Settings → Remote, as gh has; the remote's `glab` on its PATH is used today.
- [ ] Out of the alpha: a live run against gitlab.com and a self-managed instance, then on by default.

## Plugin system follow-up (review 2026-10-18)

- [x] Frozen launch set, consent fingerprints, folder-is-id, staged installs, deferred update/removal of a
      running plugin, one escaped consent dialog, bound `activeEditor()`, `--disable-plugins`, Doctor → Plugins.
      See [plugins](docs/plugins.md).
- [ ] Registry index freshness: sign a `generated`/`serial` with the index and refuse one older than the last
      seen (an old signed index verifies for ever).
- [ ] App-level plugin lifecycle, shared state and buffer events (Scratchpad loses notes across windows,
      word-count polls); unregister handles for contributions.
- [ ] `${file}` / `${selection}` / `${projectDir}` in declarative commands, output in a console, a cancel.
- [ ] Split the exported API (`Plugin`, `PluginContext`, `ActiveEditor`, `ToolWindowSide`) from the plugin
      package internals and add an `apiVersion` manifest field checked at load.
- [ ] Browse: description under the title, state pills, a refresh key; an "Updates" count on the Plugins page.
- [ ] Stream registry downloads to a temp file (one copy in memory, not four); share one registry client
      per WindowManager.

### Second review (2026-11-28)

- [x] Fix pass: setText applied at once, closed contexts, failed-start chords, data dir at launch, context class
      loader, whole argv and flat keymap and chord-prefix conflicts in the consent dialog, stalled downloads,
      scan failure keeps consents, symlink removal, stale markers, aside restore, URL redaction, id rules,
      markdown-toc retired, config import keeps security settings and drops consents, palette pickers, Doctor
      changed row.
- [x] Plugins survive releases: Browse gates on `apiVersion`, child-first `PluginClassLoader`, API snapshot guard
      (`plugin-api.txt`), published plugins link test.
- [ ] A hanging `start()` freezes window build: a watchdog or an async start contract.
- [ ] Registry: `minEditoraVersion` 1.0.0 on every entry (only Editoras before `apiVersion` still read it), example rebuilt with free
      chords, `deprecated` on text-tools / encode-tools / word-count, `needsBuffer=false` for scratchpad,
      calculator, regex-tester and color-picker, SHA-pinned actions. Needs adl's re-sign.
- [ ] One example plugin copy (`examples/` and `plugins/` both tracked; `plugins/` binaries are stale).
- [ ] Browse: the whole description and the homepage of an entry; Update from the installed row.
- [ ] Config import: program-path settings (`agentCommand`, `*DebugPath`, `terminalShell`, …) still import.

## Claude Code CLI agent follow-up (2026-12-07)

- [x] Reload an open, unmodified buffer as soon as one of Claude Code's file tools reports success, instead of
      waiting for the window's external-change check.
- [x] Replay a resumed chat's transcript (today it starts empty; the CLI keeps the conversation).
- [x] Doctor's agent row: find `claude` with `ClaudeCli.locate`, as Settings does, and say whether it is signed in.
- [x] Images in a prompt: send them to the CLI as image blocks.

## Controller decomposition

- [x] Extract exports, editing, templates, settings, run configurations, navigation, previews, Git actions,
      chrome, MCP operations, file workflows, sessions, test navigation and install prompts into owners.
- [x] Extract buffer completion/popups into `BufferCompletion`.
- [x] Keep production Java files below 10,000 lines and enforce that ceiling in `SourceFileSizeTest`.
- [ ] Continue reducing window composition and buffer presentation complexity through cohesive owners;
      the size ceiling is not a target. See [window coordinators](docs/subsystems/window-coordinators.md).

## Java editing follow-up

- [x] Audit and improve the complete typing → sync → completion → insertion → imports path, with
      real-key FX regressions and an opt-in portable JDT LS Maven-project probe. See
      [Java interactive editing](docs/subsystems/java-editing.md).
- [x] Validate sibling-module resolution in disposable Maven/Gradle projects and 75 KB Java source;
      enable JDT lifecycle joining to prevent stale import edits.
- [x] Add signature overload switching/multiline lifetime, nested snippet restoration, and grouped
      undo/redo for completion with eager or adjacent deferred imports.
- [x] Add a reproducible sustained typing harness on disposable real Maven/Gradle project copies and
      profile 16 KB–4 MB normal-mode files; reduce synchronization range-scan cost.
- [ ] Complete a human desktop typing trial and measure painted-frame latency on representative hardware.
- [x] Rebase disjoint delayed imports into their completion's undo step, retaining intervening typing,
      split-view history, redo branching, save marks, and bounded overlap fallback.
- [ ] Evaluate a context-preserving recency policy against the recorded repeated-selection ranks before
      changing semantic server ordering.
- [x] Prepare a standalone JSON-RPC reproduction and compiler proof for JDT's same-file import conflict.
- [ ] Reproduce the intermittent `Str` popup timeouts from the warmed-workspace macro stress baseline
      with request/state capture; passing follow-up runs do not establish a fix or root cause.
- [ ] Track JDT LS's conflicting import proposal for a same-file class in broken source; rerun the
      strict live probe when evaluating server updates.
- [ ] Submit the prepared standalone JDT report
      ([`artifacts/java-editing-study/jdt-import-conflict/`](artifacts/java-editing-study/jdt-import-conflict/REPORT.md))
      upstream, and rerun it against server updates.
- [ ] Design a per-session ordered synchronization worker (immutable snapshot captured on FX, diff on the
      worker, dependent requests queued behind its version) so large-file snapshots leave the FX thread.

## Recently shipped
- [x] **ADE tray icon (2026-12-20)** — native StatusNotifierItem (sd-bus), Shell_NotifyIconW and NSStatusItem through
      FFM; idle / working / waiting with the count, a menu of waiting sessions, Show ADE, Quit Editora; close to tray
      (off by default). docs/ade-tray.md, decision 0025. Left open: try the Windows and macOS icons on real machines;
      Pauta TRAY-01's AWT clause (pending, #2511); start at login on a real Mac and Windows; native review of the
      new strings. `--minimized` and start at login (TRAY-05/06/07) built.
- [x] **Java LSP ninth review (2026-10-26)** — Go to Super Method: findLinks first plus the hierarchy walk for what it
      misses; override-equivalent matches only (no static, private or overloads); fields, initializers, enum constants,
      diamond and project-class anonymous classes, library-tab anonymous classes, `this(...)` chains, switch rules;
      the nearer of two supers; cached library outlines. Focus after a close, split or other click; the save recheck
      across windows; whole one-word palette titles and terminal commands grayed without a terminal; one error per
      failed import and per repeated refusal; Doctor reads more build files; ten more orphan Javadocs. Left open:
      Method Hierarchy, Safe Delete, Shift Shift, Select In; A11, AN2 (upstream), intention preview, C17; the
      owner's deferred list.
- [x] **Java LSP eighth review (2026-10-26)** — Go to Super Method from anywhere in a member (annotations, Javadoc,
      anonymous classes, lambdas, constructors), up the type hierarchy, from library tabs, superclass first; other
      open files rechecked after a save; focus follows the chosen tab; one-word palette queries; a joining window
      waits for jdtls's ready; no on-save action under an import question; Doctor's sources hint per project;
      drag wording and package warning; the bulb apart from the bookmark in four themes; 130 stacked Javadocs moved
      (StackedJavadocTest). Left open: Method Hierarchy, Safe Delete, Shift Shift, Select In; A11, AN2 (upstream),
      intention preview, C17; the owner's deferred list (inspections, missing refactorings, usages popup, symbol
      breadcrumbs, Create Test, coverage, library sources).
- [x] **Java LSP seventh review (2026-10-26)** — Go to Super Method works (java/findLinks declared; enclosing method;
      supertypes); drag-move status, failures and build packages; the Java floor read at every start; project
      problems across windows; the import answer and a changing file; bulb on hidden tabs and in plain themes.
      Left open: Method Hierarchy, Safe Delete, Shift Shift, Select In; A11 (ambiguous paste), AN2 (upstream),
      intention preview, C17 narration timing; the bulb's second probe after typing is kept (fixes need the new
      diagnostics).
- [x] **Java LSP sixth review (2026-10-26)** — every finding: drag-moves recorded before their saves; jdtls on the
      Java its bundles need; import outcomes per project; the counter waits for jdtls; bulb in one view, themed; the
      import picker closes with its request; Go to Super Method. Left open: Paste with imports of an ambiguous name
      (A11, jdtls skips it); Smart Type after varargs (AN2, upstream); Method Hierarchy, Safe Delete, Shift Shift,
      Select In; Copy Reference's `#` form.
- [x] **Java LSP fifth review (2026-10-25) fix-next list** — drag-moves record every file's edit; the counter and
      the bulb are their file's; restart, reload and status per project; the import chooser holds its request;
      formatter profiles reset and watched in project windows; Run Context runs a project main; fold-all keeps
      the caret; small fixes. Left open: Paste with imports drops a second type (A11); Smart Type after a varargs
      argument (AN2, upstream); Go to Super Method, Safe Delete and the other absent IntelliJ chords; jdtls
      rewriting an existing Eclipse `.settings` (DV4, upstream); a Doctor hint for a JDK without sources.
- [x] **Java LSP third review (2026-10-25) fix-next list** — drag-moves and never-opened tabs reach jdtls; failed
      imports recoverable; the scope picker regression; Inline Method; loose-file roots; Smart Type generics;
      ranking and pickers; Surround With, Ctrl+J and menu prefixes; small fixes. Left open: renaming from a
      `package` line.
- [x] **Java LSP re-review (2026-10-25) fix-next list** — all eleven groups: refactorings announce the files they
      write and Project-tree renames undo as one; Move ▸ New package's real folder; Complete Statement and
      Smart Type gaps; Surround With and Generate narrowed; live project settings and excluded types; the shared
      server's clean race; failed imports explained; the outdated-jdtls button; navigation polish; small fixes.
      Left open: renaming from a `package` line (jdtls refuses it) and the two website pages (BN10, EN8).
- [x] **Java LSP review (2026-10-24) leftovers** — clean-ups / organize imports / format on save, chain
      completion, the project's import layout and formatter profile and Lombok downloads (#1333); Complete
      Statement (#1340); Smart Type completion (#1341); one jdtls shared between windows (C12, #1342).
- [x] **Commit options, bulk actions and the remaining Git items** — in the Commit window: Amend (names the
      commit, prefills its message, message-only amend, in-place warning when it is already pushed), Commit
      and Push, Sign-off (per repository, session), *Undo Last Commit*, a subject/body length guide, the last
      20 messages per repository, `commit.template`, Unstage All / Discard All, group-row menus, Space to
      stage/unstage, and per-file `+/−` line counts; `--autostash` for rebase and merge pulls; "Fetch
      automatically" (off by default; trusted folder or a repository the user fetched/pulled/pushed in this
      session; never prompts — ADR 0002); clone options (branch, depth, submodules); *Create Patch* on a Git
      Log row. Cleanup: the VCS menu in submenus, one ref-name validator (`GitRefNames`), one conflict
      classifier, a Git console that only comes forward for network commands and failures, a cancellable
      history search, rebase-aware "accept side" labels, a selectable commit message in the Git Log.
      Settings schema 110→111 (additive ×2). i18n ×6.
- [ ] Git follow-ups left by that pass: persist the recent commit messages (they are session memory —
      no existing store fitted; a small `git-commit-messages.json` would), a real wrap-column ruler in the
      message box (needs a monospaced box), `GitStatus` knowing an unborn branch so Amend can be disabled
      rather than refused on click, auto-fetch of *every* open repository rather than the active one, and
      "delete tag on remote".
- [x] Preserve preceding save identities in queued autosaves across UI acknowledgment, with deterministic
      coverage for both successful persistence and same-metadata external-change protection.
- [x] **Global and project settings use JSON instead of TOML** — `settings.json` now shares the same
      Jackson format and tooling as the rest of Editora's persisted state. Existing global TOML is
      migrated atomically on first load; committed project TOML remains readable and converts when
      explicitly opened for editing.
- [x] **Tab moves the caret to the indent on an already-indented line** — Enter inside a block leaves the new
      line carrying its indent, so Tab had nothing to add and the "repeated Tab must not pile on indentation"
      guard swallowed the keystroke whole: from column 0 (`C-a`/Home/a click) Tab did *nothing*. Both paths
      now end with the caret at the end of the leading whitespace — `Indenter.smartTab`'s no-op branch, and
      `applyLspLineIndent` when the server's indent already matches. The latter takes a `fromTab` flag because
      it is shared with on-type formatting, which fires mid-typing and must never move the caret. Found by
      probing the pure core with the reported document: the genuinely-empty-line case worked, which is why it
      looked like Tab was broken only sometimes.
- [x] **LSP snippet completions expand instead of flattening** — Editora turned every server snippet into
      literal text, which is what made Java completion feel useless: jdtls sends `java.util.${0:*};` for an
      import package and `add(${1:e})` for a method, and the placeholders arrived as characters to delete by
      hand. They now run through the same `SnippetSession` local snippets use (`CompletionMapper.snippetOf` →
      `Completion.withSnippet`; the accept path already had the branch). Two details the probe earned:
      **only a real tab stop** counts, never a bare `$`, or an unescaped `$user` from phpactor would be read
      as a variable and insert *nothing*; and `SnippetSession` had to **select** a defaulted `${0:…}` rather
      than move the caret in front of it, which also un-stranded the bundled snippets that use that form.
      Recorded against a live server by `JdtlsSnippetProbeTest`, which also pins that jdtls returns
      **packages only** at `import java.uti` — the types come after the trailing `.`, so the selected `*` is
      the whole flow rather than a nicety.
      The accept also had to start honouring the server's range **end**, not just its start: completing an
      import whose `;` already exists (`import java.ut|;`) gets a range that covers that `;`, so replacing to
      the caret left it beside the one the insert adds — `import java.util.*;;`. `CompletionEngine.replacedRange`
      is the pure rule (start clamped to the caret so typed-since chars are absorbed; end extends only *past*
      the caret and only within the line, so a stale range can't swallow the lines below), and
      `Completion.ReplaceStart` became `ReplaceRange` to carry it.
      *Deferred: nothing re-triggers completion after accepting, so reaching the class list still needs the
      user to type over the `*`; VS Code behaves the same way.*

- [x] **Auto-import no longer steals the caret** (#834) — accepting a completion whose
      `additionalTextEdits` add an `import` left the caret at the end of the inserted import line, because
      **both** of `applyLspEdits`' apply paths (`replaceText` and `MultiChangeBuilder.commit`) leave the caret
      at the end of what they inserted, and the import lands *above* the caret. `LspEditShift` already
      translated the server's edit *positions* across the accept (#410); nothing translated the **caret**
      across the edits. New pure `LspEditShift.caretAfterEdits(caret, ranges, texts)`: edits ending at or
      before the caret move it by their net length change, edits after it leave it alone, and an edit
      straddling it collapses to the end of its replacement (correct because the ranges are ascending and
      non-overlapping, so nothing later can move it again). Wired through a private `applyLspEdits(edits,
      preserveCaret)` overload, so the **public** behaviour is unchanged and **Format Document still leaves
      the caret exactly where it did** — pinned by a control test, since silently changing that would be a
      second, unrequested behaviour change. *Deferred: caret preservation for Format Document itself.*
- [x] **New ▸ &lt;file type&gt; on the Project tree** — the IDE-standard "New ▸ Java Class / Python File / YAML"
      catalog: ~50 types in seven category submenus, driven by the pure `template/NewFileCatalog` table (one
      row per type, so the menu, the `file.newFileOfType` palette picker and the tests all pick a new type up
      together). Deliberately *not* built on `TemplateRegistry`: a template is a variable-driven document
      behind a wizard, which is four interactions for "give me an empty YAML file". The pure
      `template/NewFileContent` owns every rule that turns a typed name into a path — which is what makes the
      refusals testable, since the typed string reaches the filesystem. Java files infer their package from
      the folder (`src/main/java/demo` → `package demo;`) and accept a qualified name; `package-info` /
      `module-info` are special-cased as the only legal Java file names that are not identifiers.
      *Deferred: a "New ▸" on the editor tab menu (it acts on a folder, and a tab has none but its own
      parent); per-project custom entries; remembering the last-used type.*
- [x] **Run configurations: no more run/debug `kind`, and debug honours before-launch** — the `kind` field
      decided only what the *Run* button did with an entry, so a debug-kind configuration turned Run into a
      second Debug button and could not be plain-run at all. One configuration, two buttons now; a stored
      `kind` is ignored on load and dropped on the next write (`WorkspaceState` schema 6→7, identity). The one
      thing `kind` was genuinely good for — a **keybinding** that debugs a *named* configuration — is now a
      second synthetic command family, **`debug.config.<slug>`** beside `run.config.<slug>`, which lands under
      `debug.` so `Chrome`'s existing feature rule gates it for free. `refreshRunConfigs` must scan **both**
      prefixes when dropping stale ids, or a rename strands every debug twin. The record's convenience
      constructor was deliberately narrowed to 6 args (the pre-`kind` shapes took 7 and 8) so every
      unconverted call site fails to **compile** instead of silently re-binding `"run"` to `mainClass` and
      shifting the rest — positional `String` constructors give no other warning. Separately,
      `RunCoordinator.withBeforeLaunch` became `static` + package-visible so `DebugCoordinator` shares it: it
      was private, so **the debug path ran no build step at all** and a configuration whose before-launch was
      `mvn -q compile` silently debugged the previous class files, every breakpoint on a stale line number.
      Debug runs it *after* its guards (a script type or blank main class cannot launch, so building first is
      wasted minutes), whereas Run wraps its whole dispatch. *Coverage note: `BeforeLaunchGateFxTest` pins the
      gate's semantics directly; the wiring into a live debug session needs a real jdtls plus the java-debug
      bundle, so that half is a device test.*


- [x] **Inline inlay-hint placement** (#824) — hints render **at the column they describe**, displacing the
      glyphs after them, instead of being parked at the end of the line where a multi-argument call gave no
      clue which hint belonged to which argument. The old placement was a real constraint, not laziness: a
      canvas overlay draws *over* the text and cannot push glyphs aside. Measured
      (`InlayPlacementSpikeFxTest`, kept as the record of why): injecting a node into a `TextFlow` displaces
      the following glyphs but **costs character indices** — one for a non-`Text` node, its full length for a
      `Text` node — while an unmanaged child is index-free and displaces nothing. **Displacement and
      index-freedom are mutually exclusive**, so this needed the fork: richtextfx `0.11.7-inlay.1` adds
      `Inlay`, a document↔flow `InlayIndex` translation applied at `TextFlowExt`'s index-taking methods, and
      an `inlayFactoryProperty()` mirroring `paragraphGraphicFactory` (which is what makes cell recycling
      work). Splitting is delegated to `Paragraph.subSequence` rather than hand-splitting `TextExt`, since an
      inlay column usually falls *inside* a style span. **The trap:** `ParagraphText.updateBackgroundShapes`
      does its own index walk with the same non-`Text`-is-one-char rule, so translating its ranges a second
      time would have shifted every background/border/underline by the hint width — visible as misplaced
      squiggles with nothing pointing at inlays; it uses new flow-native shape variants instead. Hints stay
      **decorations, never text** (offsets/`getText()`/selections/copies unchanged — a leak would corrupt a
      file on save). `InlayHintsOverlay` deleted.
- [x] **Inlay-hint filtering** (#823) — a server labels *every* argument of every call, so
      `System.out.println("Hello")` earned an `x:` (the JDK declares `println(String x)`). Two tiers in the
      pure, unit-tested `lsp/InlayHintFilter`: **always** drop a parameter hint whose name explains nothing
      (single letter, `arg0`/`param1`/`p2`) or merely repeats its argument (`foo(name: name)`, and the
      equally redundant `this.name`); then a `literals`/`all` mode — default **literals**, matching VS Code —
      for the rest. **Type hints are never filtered**, which is why `InlayHintSpan` now carries the server's
      `InlayHintKind`: a `: String` after a `var` is information the source doesn't otherwise have, whereas
      both rules above are about how an *argument* is named. `kind` is **optional** in the protocol, so
      `LspManager.isParameterHint` falls back to the label shape (a leading `:` is the type form) — without
      it a server that omits the kind would have its type hints become filterable. Filtering runs **before**
      `toInlayHints`, so a dropped hint never reaches the renderer. Ambiguity
      resolves toward the mode: an unclassifiable column (past the line end) is dropped in `literals`
      ("only when sure") and kept in `all`. Settings → Code Completion picker + `lsp.setInlayHintMode`;
      schema 94→95 (additive).
- [x] **jdtls organize-imports / copy-FQN / reload-project** (#746, partial) — three more of the unused
      commands. Signatures came off the jar (`JavaProtocolExtensions`): `organizeImports(CodeActionParams)`
      wants the **whole file's range**, not a caret position — a position compiles and returns an empty edit,
      i.e. silently does nothing. `projectConfigurationUpdate` is declared **`void`**, so it must go out as a
      **notification**; sent as a request it hangs until the timeout, because the server never replies to a
      method it declares as a notification. That distinction needed a new
      `LanguageServerSession.RawSink` test seam — the custom `java/…` traffic goes through the launcher's raw
      endpoint, which a `LanguageServer` test double can't see, so none of it was assertable before.
      *Still open on #746: source attachment, decompiler, JDK picker, troubleshooting-info (a Doctor row),
      smart-semicolon and string-formatting.*
- [x] **Project-wide diagnostics with autobuild off** (#743) — `java/buildWorkspace` (a custom `java/…`
      request, not `executeCommand`) plus a **scope selector** in the Problems window. The command half was
      trivial; the real work was the scoping decision, because `onDiagnostics` deliberately drops any file
      with no open tab — so a workspace build would have computed results and thrown them away, which is
      exactly the issue. `projectWideProblems` is **session state driven by explicit action** (the selector,
      or running a build), never by a tab switch, and **open-files stays the default** so nothing gets
      noisier for anyone who never runs a build. Narrowing back drops the closed files' entries, or the
      window would claim a scope it isn't showing. The build request gets a 10-minute timeout — a cold full
      build genuinely takes minutes, and timing out early would report failure while the build ran on.
- [x] **jdtls stack-trace resolution + test-file detection** (#744, #745) — two `java.project.*` commands,
      both wired as **refinements with fallback** rather than replacements. `resolveStackTraceLocation` takes
      the **whole console line** (not the filename parsed out of it) and resolves against the real classpath,
      so a frame inside a dependency or the JDK comes back as a `jdt://` URI the class-file viewer (#665)
      already opens — `StackTraceLinks.Link` gained a `raw` component to carry the line. Tried first only
      when the active buffer is java-managed; anything unresolved falls through to the existing
      `RunnerPaths`/filesystem walk, so Python and Node traces are untouched. `isTestFile` answers **null**
      rather than false when it can't tell, and `refineTestGutterWithServer` only ever turns the gutter
      **off** — a false-on-unknown would strip the gutter from every test file whenever the server is slow or
      absent. Cached per path (it runs on every tab switch). Both signatures were read off the jdtls jar with
      `javap` rather than guessed.
- [x] **LSP on-type formatting** (#740) — `textDocument/onTypeFormatting` on the server's own trigger set
      (`LspManager.onTypeTriggersOf` unions the spec's mandatory `firstTriggerCharacter` with the optional
      `moreTriggerCharacter` list — reading only the first would leave `}` and Enter unhandled on jdtls,
      which lists exactly those two as "more"). **The conflict with the existing local assists resolves as
      local-first, server-refines**: `applyCloserDedent`/`applyEnter` run synchronously as before, then the
      response goes through the *same* `applyLspLineIndent` the Tab re-indent uses, which no-ops when the
      indent already matches — so in the common case where the local assist was right there is no visible
      churn, and the two can never fight. Indentation only, never a line reformat. Gated by
      `Settings.lspOnTypeFormatting` (default **off**, schema 86→87 additive) plus the server's trigger set,
      so a server without the provider is never even asked — no per-keystroke cost for it.
- [x] **jdtls `extendedClientCapabilities` + the generate prompts** (#741, partial — see the deferred note)
      — a vendor extension, distinct from LSP `ClientCapabilities`, that gates much of what jdtls will offer.
      **Measured, not assumed**: declaring them takes the code actions at a field from **9 to 16** on jdtls
      1.60. The commands behind them are custom **`java/…` JSON-RPC requests** (`java/checkToStringStatus` →
      `java/generateToString`, …), *not* `workspace/executeCommand` — which is why they never appear in
      `executeCommandProvider.commands`, and why an `executeCommand` probe for them hangs. They reuse the
      `rawRequest` seam already built for `java/classFileContents` (#665). **Each `*PromptSupport` flag is a
      contract, not a hint**: turning one on changes that action's reply from an appliable edit into a
      `java.action.*Prompt` command the client must drive, so a flag without a picker doesn't leave the
      action as it was — it makes it appear and do nothing. `LspManagerTest` pins that invariant by deriving
      the command id from each declared flag and asserting `JdtlsGenerate` can drive it. `JdtlsGenerate` is
      deliberately **shape-agnostic**: candidates are round-tripped to the generate request *verbatim*
      (jdtls keys them by an opaque `bindingKey`), so an unmodelled field can't be dropped. New
      `ui/MultiSelectPicker` (checkbox card in the shared `OverlayHost`) — `QuickOpen` picks exactly one.
      *Deferred to a follow-up: accessors (`advancedGenerateAccessorsSupport` — these work **today** with no
      flag, so declaring it early is a regression, not a gap), delegate methods (two-level field→methods
      payload) and extract interface (two-stage: members, then destination package).* — done, see the
      next entry.
- [x] **Client-driven jdtls refactorings, the remaining generate prompts, code lenses, nested tests** —
      accessors and delegate methods are driven by `JdtlsGenerate`; `lsp/JdtlsRefactor` carries out
      `java.action.applyRefactoringCommand` (Move ×4, Extract Interface, Change Signature, and the extract
      refactorings `advancedExtractRefactoringSupport` turns into that command — jdtls offers Extract
      Interface only with that flag too). Change Signature was offered before, with no flag, and failed.
      Shapes read off jdtls 1.61 and pinned by the opt-in `JdtlsRefactorProbeTest`. Code lenses
      (`Settings.codeLens`, schema 108→109) ride the inlay mechanism at end of line; `JavaTestScanner`
      reports `Outer$Inner` targets.
      *(The rename after an extract, the ambiguous-import chooser, a Change Signature preview,
      `inferSelectionSupport`, Introduce Parameter and the move confirmation followed in the Java LSP
      review's fix pass, PR #1329.)*
- [x] **Go to Implementation / Type Definition / Declaration** (#735, #736) — the three navigation requests
      every registered server advertises and none of which Editora sent. `LspManager.requestDefinition`
      generalized into a shared `requestLocations` walk parameterized by which session method runs, so all
      four navigation requests normalize the `Location`/`LocationLink` response shapes and preserve a
      `jdt://` class-file target in one place. Implementation reuses the References-window delivery (a lone
      result jumps; a dependency-only result opens as library source); type definition and declaration reuse
      definition's single-target path. Capability-gated per buffer (`setLspImplementationAvailable` /
      `setLspTypeDefinitionAvailable`, pushed at `syncBuffer` + the ready event like rename/format), so an
      unsupported server reports that precisely instead of "nothing found" and the right-click menu never
      shows a dead entry. Wire-level tests assert each request goes out as **its own** method — routing two
      of them to the same one compiles and answers plausibly, which is exactly the bug class #725 was.
- [x] **LSP folding + selection ranges** (#738, #739) — the two requests that replace a heuristic rather than
      adding a feature, so both are built as *overrides with fallback*: `FoldManager.setServerRegions` takes
      precedence over `FoldRegions.detect` only while a server supplied regions, and `SmartSelectStack.expand`
      gained a `serverChain` parameter it prefers over the local ladder. Empty/absent restores the built-in
      path everywhere — LSP is off by default and most files have no server, so the fallback is the common
      case, not the edge one (`LspFoldingFxTest` pins it in both directions). Two pure mappers: `LspFolding`
      (drops ranges that can't fold line-wise, dedupes, and re-sorts to the detector's innermost-first
      convention, which `foldRecursivelyAtCaret` depends on) and `LspSelection` (flattens the parent chain to
      offsets, refusing a non-containing parent, a repeated range, and a cycle). **Expand-selection does not
      await the server**: the request is fired when a ladder starts and cached per `(buffer, docVersion)`, so
      the first press uses the local ladder and later presses use the grammar-accurate chain — a round-trip on
      the keystroke path is what makes an editor feel laggy, and a cold jdtls can take seconds. The folding
      request rides the existing debounced didChange pulse (no new per-keystroke work) and drops a response
      whose `docVersion` moved, since its line numbers were measured against the text we sent.
- [x] **LSP coverage floors + the workspace-edit apply path (round 4)** — closes the LSP testing arc.
      **`LspWorkspaceEditFxTest` (10)** covers the one LSP path that *writes and moves files on disk*: the
      **all-or-nothing** contract, asserted by checking the untouched files afterwards rather than the
      returned boolean (a `false` alone cannot distinguish "refused" from "half-applied, then reported
      failure"); a rename that would **clobber an existing file** is refused *up front*, before the text
      edits land; overwrite-when-the-server-says-so; creating a missing destination directory; and the two
      create/rename/delete resource operations, text-after-rename refusal, and asynchronous production
      transaction path. **Coverage floor:** a **CLASS-level** jacoco rule on `com.editora.ui.LspCoordinator` (0.34
      against 42.0%). A *package* floor was the obvious move and would have been **useless** — `com.editora.ui`
      is ~33k lines, so the coordinator could fall from 42% to zero and move the package number by about one
      point. **The rule itself was verified to bite**: raising the minimum to 0.99 produces
      `Rule violated for class com.editora.ui.LspCoordinator`, which matters because a `CLASS` include that
      names the class wrongly silently protects nothing — the same shape as #723. Result: `LspCoordinator`
      **38.6% → 42.0%**; `com.editora.ui` overall is 36.1% (note the FX tests carry most of it — a run that
      excludes them reads ~3%).
- [x] **LspCoordinator coverage (round 3)** — the last big untested piece of the LSP feature (1,004 lines,
      **25.4%**). Three FX classes, 38 tests, all mutation-verified. **`LspCoordinatorSyncFxTest` (17)** — the
      nine-term eligibility conjunction in `syncBuffer`, one test per term, because each exists for a reason
      that is expensive to rediscover: a **narrowed** buffer holds only its region so every position is offset
      and a formatting edit would corrupt the file; the large/heavy tiers keep a huge file responsive; the
      per-server toggle and the probed-availability gate. Plus the **deferred start** — only the active buffer
      syncs immediately, a background tab waits for first show (without it a restored session forked a server
      per file: ~4 extra processes, ~225 MB) — and **pom.xml routing**, including the rule that an *unprobed*
      Maven server yields no routing decision rather than attaching to plain XML first.
      **`LspCoordinatorDiagnosticsFxTest` (10)** — open-files-only scoping (a server publishes project-wide),
      canonical keying with a **real symlink** (#470 — plain `normalize()` dropped every diagnostic for a
      symlink-reached file), compact-source diagnostics preserved, retraction on an empty
      publish, and #469's clear-before-shutdown. **`LspCoordinatorNavigationFxTest` (11)** — the commands
      people actually press: go-to-definition incl. the **client half of #665** (a path-less `jdt://` target
      must take the class-file branch, not try to open a file), find-references (one hit jumps, several open
      the window), and Format Document incl. the **stale-reply guard** (the server computes edits against the
      text as it was; if the user types during the round-trip the reply must be dropped, not applied
      blind). Two more seams (`LspCoordinator.setServerAvailableForTest`, plus the test-only
      `com.editora.lsp.LspTestHooks` bridge so a `ui` test can reach the session seam) and an `LspOpsStub`
      mirroring `CoordinatorHostStub`. **Mutation-checked**: killing the deferred start, the canonical keying
      and the clear-before-shutdown produced 7 failures. Result: **25.4% → 38.6%** — the remaining ~61% is
      overlay/popup-driven (hover, code-action and hierarchy pickers), which needs an `OverlayHost` fake.
- [x] **LSP lifecycle + request coverage (round 2)** — extends the seams from the round below into the paths
      that were still unasserted, each of which is a past fix that had no regression test. **`LspSessionLifecycleFxTest`
      (11)**: idle eviction (#669) — evicts after the grace, does *not* evict while another document is open,
      and a reopen within the grace cancels it; crash-vs-teardown (#666) — a server dying on its own is
      dropped *and* reported while `shutdownServer`/`shutdownAll` are reported as neither, a repeated death
      signal reports once, and a reopen after a crash forks a fresh session; the per-root jdtls `-data` claim
      (#668) — two managers on one root get *distinct* dirs (one Eclipse workspace admits a single process),
      a released claim recycles the canonical dir so jdtls's index survives, and a non-java server gets no
      workspace at all. **`LspManagerRequestsFxTest` (17)**: the request/response round-trips that produce
      everything the user sees — go-to-definition incl. the `jdt://` class-file target that must survive
      rather than be dropped (#665), references staying file-only, formatting edits + tab-size hints,
      semantic tokens choosing range vs full by capability (jdtls is range=false) and clamped like inlay
      hints, inlay-hint span mapping with blank labels dropped, document/workspace symbols, prepareRename's
      shapes — plus two contracts of the layer as a whole: **every method degrades a transport failure to an
      empty result** rather than throwing on the FX thread, and **every callback lands on the FX thread**.
      Two more seams (`setIdleEvictionGraceForTest`, `simulateServerDeathForTest`, `hasSessionForTest`),
      all inert in production. Result: `LspManager` **37.5% → 55.6%**, `LanguageServerSession` **37.7% →
      45.3%**, package **52% → 62.4%**; jacoco floor ratcheted **0.45 → 0.58**. *Worth noting: lsp4j's
      constructors reject nulls but gson bypasses them when decoding, so the malformed-input tests build
      their fixtures via setters — which is precisely why the production null guards exist.*
- [x] **LSP test seams + protocol coverage** — the audit round below found four defects in `com.editora.lsp`;
      measuring afterwards showed why they were invisible. `LanguageServerSession` sat at **3.2%** line
      coverage and `LspManager` at **17%** (~1,480 lines between them), while every pure mapper beside them —
      `DiagnosticMapper`, `TextSyncDiff`, `SemanticTokens*`, `LspPositions`, `WorkspaceEditMapper` — was at
      **91-100%** and produced **zero** bugs. The cause was structural, not diligence: both classes were only
      reachable through a forked subprocess, so **nothing asserted what Editora actually puts on the wire**,
      which is exactly what #725 (an unreachable `TriggerCharacter` branch) and #715 (an off-by-one range)
      were. Two seams fix that — `LanguageServerSession.attachForTest` (attach an in-process
      {@code LanguageServer} as if `initialize` had completed) and `LspManager.setSessionStarterForTest`
      (create sessions without forking), both mirroring the existing `WindowManager.buildWindowForTest`
      convention and inert in production. On top of them, **45 new tests**: `FakeLanguageServer` (a recording
      test double), `LanguageServerSessionProtocolTest` (15 — the wire shape: signature-help trigger kind and
      retrigger, inlay-hint range clamping, didOpen/didChange/didSave/didClose, monotonic versions,
      full-vs-incremental sync and the identical-resync skip, sync-kind None, the queue-until-ready collapse,
      disposed-session silence), `ClientCapabilitiesTest` (11 — what we *declare*, where three features have
      already died silently: #674's `dynamicRegistration`-vs-`contextSupport` ctor trap (now handled in
      both forms), #676's all-or-nothing resource operations, #410/#445's `additionalTextEdits` resolve
      support), and
      `LspManagerLifecycleFxTest` (19 — open→managed→close routing, session sharing per root, per-server
      shutdown (the prefix-scan that once matched nothing), the command-change teardown, diagnostics dispatch
      incl. a dropped `jdt://` URI and a silenced disposed session, null-path safety, watched-file scoping).
      Result: `LanguageServerSession` **3.2% → 37.7%**, `LspManager` **17% → 37.5%**, package **~52%**, with a
      new jacoco floor of 0.45 so it cannot regress. **The suite was mutation-checked**: re-introducing #725
      and #715 in the source produced 9 failures across the new tests — they have teeth, rather than merely
      executing the lines.
- [x] **LSP audit round** (#723/#724/#725/#715) — a read of the whole LSP surface plus
      probes against a real jdtls 1.60. **(a) #723 — the Maven-aware `pom.xml` server could never start:**
      `applySupport`'s `configure` map was a hand-written `Map.ofEntries` of 22 entries against a 23-entry
      `SERVER_IDS`, and the omitted `maven-pom` is the one server whose registry default command is
      deliberately blank — so `commandFor` returned an empty argv, `available()` said false, and the gate
      never opened, while Settings, the in-app installer and Doctor all read the setting directly and
      reported it present. The map is now **derived from `SERVER_IDS`** (`commandsForAllServers`), making the
      drift unrepresentable; `LspCoordinatorServerIdsTest` also pins that each id reads its *own* Settings
      field rather than falling through the switch's `default -> java`. **(b) #724 — out-of-document request
      ranges:** the inlay-hint/semantic-token window padded by 200 without clamping, so a 27-line file asked
      for `Position(227,0)`; every response path ends in `.exceptionally(t -> List.of())`, so a stricter
      server would fail *silently and indistinguishably from "no results"*. Clamped via the pure
      `paddedWindow`. **(c) #725 — signature help always sent `triggerKind=Invoked`:** the
      `TriggerCharacter` branch was unreachable and `isRetrigger` was hardcoded false, despite the client
      declaring `contextSupport` and collecting the trigger chars; the character and the retrigger flag are
      now threaded through. **(d) #715 — inlay hints never rendered — root-caused and fixed:** the request
      range ended at `Position(lineCount, 0)`, one line past a document whose last line is `lineCount - 1`,
      and **jdtls answers an out-of-range range with an empty list rather than an error** — indistinguishable
      from "this file has no hints", which is why it read as a client-side paint bug for so long. Measured on
      jdtls 1.60 with the 27-line fixture: end `Position(27,0)` → **0 hints**, `Position(26,0)` → **6**
      (`name:`, `times:`, `prefix:`, `times:`, `radius:`, `format:`). `LspManager.inclusiveLineRange` now
      clamps the exclusive end to the true document end — `Position(lastLine, lastLineLength)` when the
      next-line form would leave the document — so the last line is still covered in full; the same range
      feeds semantic tokens. **The off-by-one is a trap worth naming:** an earlier pass in this same round
      *ruled the range out* after nine server configurations all returned 0, because its "in-range control"
      also asked for `Position(lineCount, 0)` — both sides of the comparison were out of range. What broke
      the deadlock was running the pre-existing `JdtlsProbeTest` unchanged (it returns hints) and diffing it:
      it used `split("\n")` where the new probes used `split("\n", -1)`. `JdtlsInlayRangeProbeTest` now pins
      broken-vs-fixed-vs-fixed-with-over-scan (0 / 6 / 6) against a live server, and
      `LspInclusiveLineRangeTest` covers the pure clamp.
- [x] **LSP device-test fixes** (#667/#674/#676 follow-ups; #681's follow-up #715 fixed in the audit round above) — five device-reported
      failures, **four with root causes unreachable by reading our own code**; a standalone probe driving a
      real jdtls (`JdtlsProbeTest`, opt-in `-Dlsp.probe=true`, self-skipping) settled them.
      **(a) Format Document mangled the file:** the fork's `MultiChangeBuilder` applies replacements
      *sequentially against the progressively-edited document* (already documented in CLAUDE.md), but
      `applyLspEdits` fed it **ascending** absolute offsets computed against the ORIGINAL text — so the first
      length-changing edit shifted every later one. Now applied **descending** (the LSP spec's own rule).
      The pre-existing test passed only because it used same-length replacements, where order is invisible;
      two regression tests now cover growing and shrinking edits. Shared by quick fixes + multi-file rename.
      **(b) Signature help returned nothing:** jdtls *advertises* `signatureHelpProvider` (trigger chars
      `(` `,`) but its handler returns empty unless `java.signatureHelp.enabled` is pushed — it ships OFF
      (VS Code's Java extension sets it in its own defaults). Proven on a live server: same position, 0
      signatures before the flag, both overloads after. Same class as #468's `provideFormatter`. Also fixed
      the trigger itself: with auto-close on, `(` arrives as a 2-char `()` insert and the `length()==1`
      guard rejected it. **And a self-inflicted one:** an attempt to add context support used
      `SignatureHelpCapabilities(sigInfo, true)`, whose second arg is **dynamicRegistration** — that made
      jdtls stop advertising the capability entirely (the probe caught it instantly); context support is a
      separate setter. **(c) Class rename didn't move the file:** jdtls's `isResourceOperationSupported()`
      is all-or-nothing — it emits a `RenameFile` only when the client declares Create AND Rename AND
      Delete. We declared only Rename, so jdtls silently stripped the move. Verified: the probe now shows
      `RESOURCE-OP RenameFile OldName.java → NewName.java`. Create/delete are now mapped and staged by the
      same transactional resource-operation path. **Verified-clean by the same round:** #678 incremental sync — a shadow
      comparison reported byte-identical server/buffer documents, killing the theory that it was corrupting
      the file; it was one step from being needlessly reverted.
      *#715 root-caused and fixed in the audit round below: the request range ended one line past the end
      of the file, which jdtls answers with an empty list rather than an error.*
- [x] **Doctor — external-tool health screen** — `view.doctor` opens a Welcome-style tab reporting the
      health of every external CLI (git/gh/rg/mmdc/maid/dot/plantuml/typst, the enabled LSP servers, the
      3 debug adapters, run interpreters, build tools, agent CLI, installer prereqs) with fresh
      off-thread probes, versions, tips, and Install…/Settings… fix actions. Pure `doctor/` package
      (model + rules + probes + service, unit-tested) + `ui/DoctorPane`/`DoctorCoordinator`; disabled
      features are gray terminal rows and never probed. Review pass 2026-10-17: needed-vs-optional state,
      problems first, in-place rows (focus kept), Copy Report, Turn on, AI provider/container/WSL rows.
      *Deferred: probing a remote project's host, per-row re-check.*
- [x] **jdt:// chained navigation** (#684) — deferred from #665: the read-only library-source tab has no
      filesystem path, so `M-.` inside it was dead. `LspCoordinator.librarySources` (weak-keyed) records
      each library tab's own jdt URI + the workspace anchor file whose session produced it;
      `gotoDefinition` branches to `libraryGotoDefinition`, which requests definition **with the jdt URI
      as the document URI** on the anchor's session (`LspManager.definitionAt`, sharing the jdt-aware
      target mapping via the extracted `requestDefinition`). Results chain: file targets open normally,
      further library targets open/re-select their own tabs (each recorded as a new chain point).
      **Device-test flag:** jdtls answering definition on a jdt document it served (without a didOpen) is
      the live-verification item — on a server that refuses, the flow degrades to the "no definition"
      status, nothing worse. *Deferred: hover/references inside library source; the right-click LSP menu
      in library tabs (gated on isLspActive, which a path-less buffer deliberately isn't).*
- [x] **LSP call/type hierarchy** (#682) — `prepareCallHierarchy` + incoming/outgoing calls and
      `prepareTypeHierarchy` + super/subtypes into a new **Hierarchy** tool window (`ui/HierarchyPanel`,
      the `ReferencesPanel` model; id `hierarchy`, default-hidden, opened by the commands, availability
      riding the same LSP-managed gate as Problems/References). **Lazy per-node expansion**: each
      `TreeItem` holds a PENDING marker child and fetches its children on first expand — one server
      request per node; a direction flip (Callers|Callees / Supertypes|Subtypes toggle) re-roots the tree
      from the same anchor and drops in-flight responses from the old direction. Neutral
      `LspManager.HierarchyNode` carries the opaque lsp4j item for expansion + a navigable position
      (null file for a JDK type — shown, not clickable); `hierarchyAnchor` routes child requests to the
      originating session. `StructureIcons.forKind` reused for row glyphs. Commands `lsp.callHierarchy`/
      `lsp.typeHierarchy`/`tool.hierarchy` (palette-only; user-bindable). *Deferred: hierarchy entries in
      the editor right-click menu, jdt:// targets opening library source from the tree (#684's machinery),
      cycle detection beyond the server's own.*
- [x] **LSP incremental document sync** (#678) — under `TextDocumentSyncKind.Incremental` the session now
      sends the minimal splice instead of the whole document. **Shadow-diff, not event accumulation**: a
      per-uri shadow of the text the server last received (`shadows`, invariant: always equals the server's
      copy after every send) is diffed against the flush's full text by the pure **`TextSyncDiff`**
      (common-prefix/suffix scan, O(n), surrogate-pair-safe boundaries — a split pair would put half a
      surrogate in the JSON; UTF-16 line/col via `rangeOf`) — chosen over converting RichTextFX
      `PlainTextChange`s because ordering bugs there corrupt the server copy silently and forever; the
      diff is immune by construction (2,000-step seeded randomized convergence test). The full-vs-delta
      decision happens INSIDE the queued send (capabilities post-initialize; shadow read in send order);
      an identical-content flush now skips the send entirely (the pre-request `changeDocument` syncs
      become free); every 256th delta goes out full as a divergence safety net; didClose/didOpen reset the
      shadow; Full/unspecified servers keep the exact previous behavior. Client alloc note: the flush
      still materializes `getText()` once — the win is transport + server-side processing; avoiding the
      client-side string means accumulating editor events, deferred for the correctness reason above.
- [x] **LSP inlay hints** (#681) — `textDocument/inlayHint` over the visible window (+ the semantic-tokens
      pad), on the same cadence (didChange debounce, scroll-settle, ready, syncBuffer). Rendering is
      **end-of-line aggregation**: `editor/InlayHintsOverlay` (the `InlineValuesOverlay` clone — lazy,
      coalesced, 1×1 when empty) draws each line's hints joined in (line,col) order (pure
      `LspCoordinator.aggregateInlayHints`, unit-tested) after the line's last glyph — deliberately NOT
      mid-line, which would overdraw following glyphs; true inline placement needs document-model segments
      (deferred). **Superseded by #824**, which added exactly those segments in the fork — the overlay and
      the aggregate are both gone. `Settings.inlayHints` default **off** (they're divisive), schema 84→85
      additive; Settings → Code Completion checkbox (disabled while LSP is off) + palette
      `view.toggleInlayHints`; `docVersion` guard drops stale responses. `inlayLabel` joins label parts.
      *Deferred: `inlayHint/resolve` tooltips, `workspace/inlayHint/refresh`.*
- [x] **Semantic-tokens delta** (#679) — client declares `requests.full.delta`; the manager caches
      `{resultId, data}` per document URI (cleared on close/shutdown; a crashed server's replacement
      rejects the old id → error → fallback to full + state cleared, self-healing). The whole-document
      branch (range-less servers like jdtls) asks `semanticTokens/full/delta` when state is held; the
      pure/unit-tested **`SemanticTokensSplice`** applies the edits **descending by start** (they index
      the OLD array) and refuses an out-of-range splice with null → plain full retry, so a stale delta
      can never decode into a corrupted token array. A server answering a delta request with a fresh full
      set (its right per spec) is handled. Range-capable servers are untouched (viewport requests already
      bound their cost). *Deferred: `workspace/semanticTokens/refresh` (server-initiated invalidation).*
- [x] **Canonical-path cache on the diagnostics path** (#680) — `PathKeys.canonical` now caches successful
      `toRealPath` resolutions (LRU 2048, access-ordered, synchronized) — the LSP publish path runs
      `PathKeys.key` for every open tab per publish, and jdtls bursts project-wide on open, so a cold
      multi-tab open paid N_publishes × N_tabs per-component stat chains on the FX thread. Invalidated
      wholesale on rename/delete/project-watcher external change/window focus regain. **The not-exists
      fallback is deliberately never cached** — a Save-As target resolves normalized pre-creation and its
      real form can differ post-creation (macOS `/tmp`→`/private/tmp`); caching it would re-introduce the
      #470 silent diagnostics drop (unit test pins this with a real symlink). All other `canonical()`
      callers (notes/history keying) share the win.
- [x] **LSP $/progress** (#683) — client declares `window.workDoneProgress`; the session implements
      `createProgress` (accept the token; lsp4j's default throws) + `notifyProgress`: a Begin routes
      `onStatus("Progress", title — message (pct%))` (pure/unit-tested `progressText`), an End routes
      `("ProgressEnd", message)`. Per-step Report notifications are deliberately NOT echoed — jdtls emits
      hundreds and the echo is one line; the bar alone says "still working". `onServerStatus` maps
      Progress → bar on, ProgressEnd → bar off (a boolean bar, so overlap with the startup lifecycle is
      benign). JDT's separately advertised `language/progressReport` channel is handled the same way and
      coalesces intermediate updates. *Deferred: a determinate (percentage) loading bar — needs a StatusBar API change.*
- [x] **LSP didChangeWatchedFiles** (#677) — external changes reach the servers instead of leaving their
      project models stale until restart. Client declares `workspace.didChangeWatchedFiles` (static push,
      no dynamic watcher registration). Sources: **(a)** the ProjectPanel filesystem watcher — the drain
      loop now also emits typed `FsChange{path, CREATED/CHANGED/DELETED}` batches to an injected
      `setFsChangeSink` (dir from `key.watchable()`, Editora temp names skipped, posted to FX); **(b)**
      `reloadAllFromDiskSilently` (branch switch/pull) and the single-file external reload notify each
      reloaded path as CHANGED — this path matters because the watcher only covers the root + expanded
      dirs. `LspCoordinator.watchedFilesChanged` coalesces bursts (300 ms `PauseTransition`, latest kind
      wins per path) → `LspManager.notifyWatchedFiles` routes one batch per live session filtered by the
      pure/unit-tested `eventsUnderRoot` (path-component containment, so `/proj2` never matches `/proj`).
      Editora's own saves also flow through the watcher — redundant beside didSave but harmless (VS Code
      sends both). Dynamic registrations are tracked in the session's effective capabilities; watcher events
      remain a conservative root-wide superset of registered globs. Ambient; no new command/setting.
- [x] **LSP rename + resource operations** (#676) — `prepareRename` + `textDocument/rename`, with
      request-time version/snapshot guards and a multi-file checkbox preview. `WorkspaceEditMapper` retains
      versioned text edits and maps create, rename, and delete operations. The coordinator stages filesystem
      changes transactionally, rolls them back on failure or a stale buffer, applies text only after staging
      succeeds, and refreshes/ closes/remaps affected UI state. Production application loads unopened files
      asynchronously and runs create/move/delete/cleanup I/O on virtual threads; direct synchronous application
      remains only as a focused test seam. `F2` in vscode/sublime/intellij (+mac) keymaps; right-click
      "LSP: Rename Symbol…" is gated on the effective rename capability. Disk resource operations are not part
      of the editor's per-buffer undo history.
- [x] **LSP document highlight** (#675) — `textDocument/documentHighlight`: occurrences of the symbol
      under the resting caret, Read vs Write shaded differently. Neutral `editor/OccurrenceSpan` record
      (editor stays lsp4j-free); `editor/OccurrenceHighlightOverlay` is a structural clone of
      `SearchHighlightOverlay` (mouse-transparent Canvas, coalesced per pulse, visible-paragraphs-only,
      1×1 texture when empty — the common case). Trigger: a 300 ms `PauseTransition` caret-idle timer per
      buffer (`installOccurrenceTrigger`, both views; three field checks per caret move when off); any
      caret move clears the wash at once (stale spans paint the wrong word) and re-arms. The coordinator's
      `requestOccurrences` gates on `documentHighlightProvider` and drops a response whose `docVersion`
      moved (in-flight edit ⇒ meaningless offsets). No command/setting — ambient, riding the LSP master
      toggle. *Deferred: a visibility toggle if the wash proves noisy; split-view second-area overlay
      (matches the search overlay's primary-view-only behavior).*
- [x] **LSP signature help** (#674) — `textDocument/signatureHelp`. Client declares markdown docs +
      `labelOffsetSupport` + `activeParameterSupport`; the pure/unit-tested **`lsp/SignatureFormat`**
      resolves the active signature + the active parameter's `[start,end)` span (label offsets win;
      the string-label fallback is a whole-token search so param `a` can't bold the `a` in `ab`; the
      per-signature `activeParameter` (3.16) wins over the help-level one; out-of-range → unbolded).
      Auto-trigger: `EditorBuffer.maybeTriggerSignatureHelp` on the immediate `multiPlainChanges`
      subscription — three field checks per edit when off, fires only for a single typed char in the
      server's advertised trigger/retrigger set, deferred a pulse (the `maybeAutoFill` caret lesson);
      pushed via `setLspSignatureTriggerChars` at syncBuffer + the ready event. The popup (coordinator,
      the hover-popup card style) deliberately survives caret *column* moves — typing arguments — and
      closes on Escape/scroll/click-away/leaving the line/a refresh that finds no signature; the
      typing-pause didChange listener re-requests while showing, so the bold parameter tracks commas and
      the popup self-closes after `)`. Palette `lsp.signatureHelp` (no default chord; user-bindable).
      *Deferred: up/down cycling through overloads while open.*
- [x] **LSP code actions / quick fixes + `workspace/applyEdit`** (#670) — the highest-value gap the Java
      LSP review found: `textDocument/codeAction` was entirely absent, locking out most of what jdtls can do
      (quick fixes, organize imports, generate members, extract/inline). Client capabilities now declare
      `codeActionLiteralSupport` (without it servers return bare Commands), `resolveSupport("edit")` +
      `dataSupport` (jdtls defers the edit to `codeAction/resolve`), and `workspace.applyEdit` +
      `workspaceEdit.documentChanges`. `LspCoordinator.codeActions` (command `lsp.codeActions`, the
      right-click "LSP: Code Actions" item gated on the server's capability, `C-.`/`Cmd-.` in the
      vscode/sublime/intellij keymaps; CUA stays LSP-free, Emacs palette-only) pre-syncs the document,
      requests actions over the caret/selection **with the retained RAW lsp4j diagnostics overlapping the
      range as context** (`LspManager.rawDiagnostics`, open-documents-only so project-wide publishes don't
      accumulate; the mapped neutral `LspDiagnostic` loses the code/source/data a quick fix keys off), and
      shows a QuickOpen picker (preferred first, disabled dropped). Applying handles all three action
      shapes: inline edit, resolve-then-edit, and command-style — `LanguageServerSession.applyEdit` now
      implements the server→client `workspace/applyEdit` request (lsp4j's default *throws*, so any
      server-initiated edit used to error) and routes through the pure/unit-tested **`WorkspaceEditMapper`**
      (both wire shapes — legacy `changes` map + modern `TextDocumentEdit[]`, same-file batches merged into
      one undo unit) into the guarded asynchronous workspace-edit transaction. Create/rename/delete operations
      are supported; non-file URIs and snippet edits still refuse the complete edit. Closed files load into
      background tabs without disk reads on the FX thread. Unit tests cover both shapes, resource rollback,
      stale versions/snapshots, provider forms, and diagnostic overlap. *Deferred: an inline lightbulb gutter
      indicator and auto-"source.organizeImports" on save.*
- [x] **Java LSP review batch** (#665–#669, from a deep review of the jdtls path) — five fixes in one branch.
      **(a) `jdt://` definitions (#665):** `uriToPath` threw on jdtls's class-file URIs and the target was
      silently dropped, so `M-.` on `String`/`List`/any dependency symbol said "no definition" — the most
      common Java navigation. Now a definition-only path keeps the URI (`Target.classFileUri`), fetches the
      source via the raw `java/classFileContents` request (`LanguageServerSession.rawRequest` over the
      launcher's JSON-RPC endpoint — the typed proxy can't express a custom method), and opens it in a
      read-only Java-highlighted path-less buffer (the `openTechnicalDictionary` pattern), deduped per URI by
      a weak-value map so a repeated jump re-selects the tab. References stay file-only (the panel is
      file-based). **(b) crash auto-restart (#666):** a server that died mid-session was *detected*
      (`onExit → markDead → dropSession`) but never *recovered* — `syncBuffer` only re-ran from
      settings-applies or `onBufferShown`, and a crashed buffer isn't in the deferred set, so LSP stayed
      silently dead until a manual restart. `dropSession` now distinguishes crash from deliberate teardown
      (`dispose()` sets its flag before killing, so dead-but-never-disposed ⇒ crashed), notifies the
      coordinator on FX, which clears the dead session's stale diagnostics and routes affected buffers back
      through `syncBufferWhenShown` (active → refork now, background → on first show) — capped by a pure
      sliding-window decision (≤2 restarts/5 min per server+root, unit-tested) so a crash-looper isn't
      re-forked forever. `markDead` also fires `onStatus("Error")` so an instant startup death stops the
      loading bar in ~1 s instead of the 60 s initialize timeout. **(c) Format Document staleness (#667):**
      the one nav/format flow that didn't `changeDocument`-sync before its request (goto/refs/hover all did),
      so formatting right after typing formatted the ~300 ms-stale server copy; plus `applyLspEdits` now
      *skips* an edit whose start line lies beyond the document (unambiguously stale — no valid edit begins
      past EOF) instead of clamping it onto the last line; column clamping stays (it's the LSP spec's rule).
      **(d) multi-window jdtls `-data` (#668):** `LspManager` is per-window and the workspace dir is a pure
      hash of the root, so two windows on one Java root forked two jdtls against one Eclipse workspace. A
      *static* (cross-window) claim registry now hands the second claimant a `-2`-suffixed dir; claims are
      released on every session-end path (drop/shutdownServer/shutdownAll/lost-putIfAbsent-race). In-process
      only — a second Editora *process* can still collide (rare, pre-existing; the earlier audit's live
      two-jdtls repro note stands — this is defensive isolation, two JVMs sharing one index is racy at best).
      **(e) idle session eviction (#669):** `closeDocument` only removed URI routing, so browsing N roots
      accumulated N live server JVMs until window close; a session with no open documents is now disposed
      after a 3-min grace (timer on a shared daemon scheduler, the *decision* re-checked on the FX thread so
      it can't race a re-open; reopening cancels it). Unit tests: claim/release + candidate naming, the
      crash-window decision, `classFileTitle`/`rawStringResult`; FX test: beyond-document edit skipped while
      valid edits apply. Deferred → #670 (code actions / quick fixes + `workspace/applyEdit`, the highest-value
      missing feature).
- [x] **Rebinding a prefix chord silently disables everything under it** (#438) — the keybinding editor's
      conflict check was `keymap.commandFor(chord)`, an **exact** match only, so recording a lone `C-x` (a
      prefix of `C-x C-s`/`C-x C-f`/`C-x C-c`/…) matched nothing → no warning → every `C-x …` binding dead
      (the dispatcher resolves `C-x` to a command before the second key). New pure
      `KeybindingEdits.conflicts(active, proposed, forCommand)` returns the collisions both ways —
      **SHADOWS** (proposed is a prefix of an existing chord → breaks it) and **UNREACHABLE** (an existing
      chord is a prefix of proposed → new one never fires) plus **EXACT** — whole-token prefix (so `C-x` isn't
      a prefix of `C-xy`). `SettingsWindow.rebindWithConflictCheck` lists the affected shortcuts in the confirm
      dialog (6-catalog i18n, apostrophe-safe MessageFormat verified). 6 new unit tests incl. one documenting
      that the old exact-match check saw no conflict where three bindings live.
- [x] **HTTP client silently drops a JDK-rejected header** (#440) — `send()` wrapped `b.header()` in a
      `catch (IllegalArgumentException) { /* skip */ }`, so a header the JDK rejects (a pasted value with a
      trailing `\r\n`, an embedded control char, or a restricted name like `Host`) went out **missing** with no
      status/report note → an unauthenticated request and a mystery `401`. Nuance found by executing the repro:
      `HttpAuth.normalizeHeaders` **already `.strip()`s Authorization**, so that header was fine — but a
      *custom* auth header (`X-Api-Key`/`X-Auth-Token`, common) with the same paste artifact was dropped. New
      pure `HttpHeaders.partition` trims **every** header value (spec-safe OWS strip) and separates the
      sendable from the un-sendable, validating against the real `HttpRequest.Builder`; `run` surfaces the
      un-sendable ones as `HttpResult.warnings` shown atop the report (`HttpResponseFormat`). **Proven end to
      end against a real `com.sun.net.httpserver` server** that reports the header it received: a custom auth
      header with a trailing newline now arrives trimmed (`expected: <sk-secret-123> but was: <null>` on the
      old code), and an injection value (`a\r\nX-Injected: evil`) is surfaced, not sent.
- [x] **Symlinked repo root → "not in repo"** (#434) — `GitService.repoRelative` (and `GitCoordinator.rel`)
      compared a git-reported root (symlink-resolved by `rev-parse --show-toplevel`) against an as-opened file
      path, so `f.startsWith(r)` failed for any repo reached through a symlink (macOS `/tmp → /private/tmp`, a
      symlinked work dir) → null → Compare-with-HEAD / stage / unstage / revert / history all "not in repo".
      Now `repoRelative` symlink-resolves **both** sides via `GitService.realPath` (`toRealPath`, falling back
      to a nearest-existing-ancestor resolve for a not-yet-saved/deleted file, then plain normalize), and
      `GitCoordinator.rel` delegates to it. **Reproduced with real git + a real symlink on this box** (`root`
      = `.../realrepo`, `file` = `.../linked/a.txt` → null before, `a.txt` after); the git commands that take a
      `-- <abspath>` pathspec (gutter diff, blame) were already fine because git resolves the symlink itself.
      Unit test with a real `createSymbolicLink` temp repo fails on the old code (`expected: <a.txt> but was:
      <null>`); the pure fake-path tests still pass via the fallback.
- [x] **SFTP password lifetime (#437, security / defense-in-depth)** — the connect form wipes the `char[]`
      secret, but `session.addPasswordIdentity(new String(secret))` kept a String copy on the **session's
      identity list for the entire connected session** (hours), defeating the wipe at MINA's String-only
      boundary. Since a password is only needed for the initial handshake (SSH re-keys against the host key,
      not the password), `RemoteFileSystems.authenticate` now `removePasswordIdentity`s it in a `finally` right
      after `session.auth()`, shrinking the copy's reachable lifetime from "until disconnect" to "the
      handshake". The unavoidable String at the MINA boundary stays (no `char[]` client API; the issue notes
      this) — this closes the *duration*, not the copy. Auth extracted into a testable `authenticate(session,
      conn, secret, timeout)`; **proven against a real in-process SSH server** — after auth
      `ClientSession.passwordIteratorOf(session)` is empty (success and rejected-password paths both), failing
      on the old code (`expected: <false> but was: <true>`). Completes the SFTP hardening trio (host key #487,
      this).
- [x] **Windows cmd metacharacter injection in "Open Terminal Here"** (#413, security) —
      `DesktopActions.terminalArgv` built `cmd /c start cmd /k "cd /d " + dir`, splicing the folder path into a
      `cmd.exe` command line. A repo shipping a directory named `repo & calc.exe & rem ` (every char legal in a
      Windows folder name) ran `calc.exe` when the user picked Open-Terminal-Here on it. Fixed by construction:
      the path is delivered as the child's **working directory** (`ProcessBuilder.directory`, i.e. CreateProcess
      `lpCurrentDirectory`, parsed by no shell) and the argv is fixed literals (`cmd /c start "" cmd /k`); a new
      `DesktopActions.Command{argv, workingDir}` record carries the split. mac/linux exec their launcher directly
      (no shell) so their path-as-argv was always safe; **Reveal-in-Explorer was never a command-injection vector
      either** — `explorer.exe` is launched directly and runs no subcommand (documented, not "fixed"). The
      injection-closure is proven by a pure test (the malicious path appears in no cmd argument, fails on the old
      code); **the launch behaviour — that `start ""` opens a console inheriting the working directory — is the
      one part unverifiable on macOS and wants a Windows device-test** (per the issue's own caveat).
- [x] **SFTP host-key verification (GHSA-p4qf-p7q6-2mrw)** — the initiative's top open security item, and the
      first of the deferred backlog. `RemoteFileSystems` passed **`AcceptAllServerKeyVerifier`**, so SSH's
      entire security model was off: a MITM on the path presented their own key, Editora connected without a
      word, and with `AuthMethod.PASSWORD` **sent them the password** — plus the plaintext of every file
      browsed/opened/saved, modifiable in flight. Now a `KnownHostsServerKeyVerifier` over **`~/.ssh/known_hosts`**
      (deliberately the same file `ssh` uses — a host already trusted at the terminal doesn't re-prompt, and an
      entry Editora writes is honoured by `ssh`), with the three outcomes SSH requires: known+match → silent;
      **unknown → a trust-on-first-use dialog** showing `host:port`, key type and the `SHA256:` fingerprint,
      written to the file only on acceptance; **known+different → refused outright, without asking** (offering
      a button there is how a MITM gets clicked through). The prompt is a `HostKeyPrompt` injected by
      `RemoteCoordinator`: called on an SSH I/O thread, marshalled to FX, blocking (the handshake can't
      proceed until the user decides), bounded at 2 min so an unanswered dialog can't park an I/O thread, and
      **fails closed** on timeout/interrupt/no-UI. **Proven against a real in-process SSH server and a real
      impostor** — a second `SshServer` on the same port with a different host key: 9 tests across
      `HostKeyVerificationTest` (MINA's contract) + `RemoteFileSystemsHostKeyFxTest` (Editora's wiring, via a
      real SFTP subsystem). All 4 wiring tests fail on the old code, one of them stating the bug exactly:
      `the user said no ==> expected: <false> but was: <true>`. Deferred → #486 (the 20 s connect timeout can
      expire while the host-key dialog is open).
- [x] Appearance / Interface / Tool Windows / Advanced audit — **the last four Settings pages; the initiative's
      final sweep** (23 features audited in all). *Caveat: the audit agent hit its session limit before
      reporting, so this pass is mine alone and is narrower than the others — Themes/UserThemes CSS loading and
      the ToolWindowManager available-vs-visible round-trip were NOT covered and are still worth a look.*
      **User themes now survive real-world files:** a theme that points the standard tokens at its own palette
      (`-color-bg-default: -color-dark-1;` — ordinary authoring; the bundled themes *and* upstream AtlantaFX
      all use literal hex, which is why the happy path hid it) parsed as *no colour* → bg defaulted to white
      and `dark=false`, so a dark theme rendered dark chrome around a white editor with the light syntax
      palette; `parseColor` now follows the reference (bounded, cycle-safe) and no longer matches a longer
      token that merely starts with the one asked for (`-color-bg-default-hover` was returned as the
      background — proven by a test that fails on the old code). And **any** `.css` in the folder became a
      selectable theme: an empty or half-written file showed up in the picker and stripped AtlantaFX from the
      whole app when chosen — a theme must now declare at least one `-color-*`/`-fx-*`.
      **ToolWindowManager's available-vs-visible split: verified CLEAN**, by execution rather than reading —
      a transient `setAvailable(false)` never writes back a preference, an availability round-trip doesn't
      resurrect a window the user hid, and it restores the button without popping the window open. Previously
      only the pure predicate had a test; the manager's state machine now has four.
      **"Reset to Defaults" restored 23 of 181 fields.** A hand-written list of setters that had rotted for
      years: every setting added since (all of AI, LSP, Debug, Mermaid, TODO, the previews, the build tools,
      Simple mode, `keymap`, `uiLanguage`, `fillColumn`…) was missed, so the button silently left ~87% of
      preferences untouched — and left `aiApiKey` sitting there. Replaying the exact old setters against a real
      `Settings` shows it plainly (`aiApiKey: 'sk-ant-…MY-BILLABLE-KEY'` survives a "reset"). Now
      `Settings.resetToDefaults(live)` copies the properties **Jackson already persists** (mutating in place —
      every window holds that instance) and re-applies the two documented exceptions, so a new field is covered
      the day it is added. Verified Jackson *replaces* list-valued settings rather than merging them.
      **And I finished the job I started in #483:** that PR locked `settings.toml` to 0600 but I never grepped
      for the other writers — **`ConfigExporter` zips the whole config dir (key included) into `$HOME` at
      0644**, and `DebugLog`'s `editora-session.log` was 0644 too. Locking the original and not the copy
      protects nothing. Both now go through one shared `ConfigWriter.createOwnerOnly` (a creation attribute, so
      never briefly readable) — the *third* and *fourth* instances of the world-readable-secret shape after MCP
      #467 and AI #483. **When a fix lands on a secret, grep for every other writer of it.**
- [x] AI audit (per-feature bug hunt) — **2 credential leaks**, verified by pointing Editora at a **fake local
      endpoint** and reading the bytes it actually sent. **The critical one needed no user action at all:**
      `AiCoordinator.apiKey()` fell back to `System.getenv("ANTHROPIC_API_KEY")` **with no provider check**, so
      a user with that variable exported (universal for Claude Code users) who picked the **OpenAI-compatible**
      provider — the local LM Studio/Ollama path, whose `requiresApiKey()` is *false* because a local server
      needs no key — silently shipped their Anthropic credential to whatever `aiEndpoint` pointed at:
      `Authorization: Bearer sk-ant-api03-…`, captured on the wire, with the Settings key field **empty** so
      nothing on screen suggested a key existed. `aiEndpoint` is free text, so that host need not be loopback.
      Worse, **inline completion** fires it per idle pause, unprompted; and the env key also satisfied the
      `apiKey().isEmpty()` "not configured" gate, so the feature reported itself ready and began transmitting
      code. Now the pure, unit-tested `AiCoordinator.effectiveKey(configured, provider, envKey)` only consults
      the variable for the provider it belongs to. **The second:** `settings.toml` — which holds that key — was
      written with the default umask (**0644**) in a **0755** config dir, i.e. world-readable, the same shape
      the MCP audit (#467) fixed for its bearer token. Fixed at the `ConfigWriter` chokepoint, so it covers
      *every* config file (`notes.json` is private too), as a **creation** attribute (never briefly readable,
      no extra syscall) that also re-tightens a file left 0644 by an older version. **Also: CLAUDE.md
      documented none of it** — zero mentions of `AiService`/`AcpClient`/`AiCoordinator`/`AgentCoordinator`,
      and the Settings bullet still claimed the AI page was "an empty coming-soon placeholder [that] was
      dropped" — for the only feature in the app that transmits the user's source code to a third party. Now
      has an `ai/`+`agent/` bullet carrying the credential invariants. Deferred → #480 (one shared `aiApiKey`
      across providers → switching sends the old key to the new endpoint; needs per-provider fields + a
      migration), #481 (a key sent in cleartext to a **non-loopback** `http://` host — but plain-http
      *loopback* is the intended local-inference design, so "require https" is not the fix), #482 (a hanging
      endpoint may wedge the single-thread `ai-service` executor for the session — **unverified**, reasoned).
      **Verified clean, with what was run:** the request body carries only the system prompt + language + the
      `prefix<CURSOR>suffix` window (explain/rewrite send `getSelectedText()`, **not** the buffer; no file path
      or name is transmitted; `AiRequests.truncate` caps at 120k); `aiEnabled`+`aiSupport`+`!simpleMode` are
      ANDed consistently in both coordinators; SSE `[DONE]`/empty-`data:`/`MissingNode` handled (a real stream
      parsed end-to-end through the fake server); `AiService`'s generation guard is double-checked and
      `rewriteSelection` re-verifies the text at `[start,end)` before replacing; the ACP agent is
      `ProcessRegistry.track`ed + `killTree`d and **drains stderr past the log cap** (the LSP/DAP deadlock,
      correctly avoided); every `AcpClient.Host` callback marshals via `Platform.runLater`, no `.get()`/
      `.join()` on FX. **Repro NOT pursued:** ACP `fs/read_text_file` has no path confinement, but the agent is
      a local process the user launched with their own privileges and can read those files directly — defence
      in depth, not a privilege boundary.
- [x] Editor-preview audit (per-feature bug hunt) — 4 fixes across the **N-parallel-implementations** cluster,
      driven against **real oracles**: croniter (a venv under the scratchpad), Python's `csv`, and `ssh -G`.
      **The two halves of the audit met in the middle:** a differential test of `CronExpression.nextRuns` vs
      croniter over 21 expressions found **0 disagreements** — the engine is exact, including the Vixie
      day-of-month/day-of-week **OR-rule** — while a *self*-consistency check of `describe()` against
      `nextRuns()` found the **English says the opposite**. `dayPhrase()` joined the two day parts with
      **" and "** (`0 0 13 * 5` → "day 13 of the month and on Friday" = Friday the 13th; it fires every Friday
      *and* every 13th), and gated on `coversAll()` while `matches()` gates on `isStar()` — so `0 0 1-31 * 5`
      dropped the field that forces the OR and claimed "on Friday" while firing **daily**. `CrontabPreview`
      renders both in one row, so it contradicted itself on screen. Both now derive from `isStar()` + " or ".
      Also **`0 0 * * 6-7` — the canonical weekend cron — was a "syntax error"**: `CronField.value` folded
      7→Sunday-0 *before* the range bound was read, making `lo=6, hi=0`; Vixie expands over 0-7 and folds
      after, so `parse` now uses `parseMax = max+1` for DOW and normalizes 7→0 once every range is expanded.
      And the shared seam: every `set*PreviewEnabled` asked **"is this file my format?"** instead of **"does
      this file still have a preview?"**, wrong in both directions — XML's tree rides `structuredPreview` but
      `isStructured()` is false for XML, so turning it off **stranded** the buffer in PREVIEW where every
      `scheduleRenderPreview` branch misses and falls through to the **unconditional Markdown tail** (it renders
      the XML source as Markdown) with `hasPreview()`=false removing the toggle needed to escape; conversely a
      workflow *is* YAML, so turning off structured **evicted** it from the GH-Actions preview and clobbered a
      view mode persisted per file. One `reconcilePreviewMode()` (= the `!hasPreview()` test the GH-Actions
      sibling alone already had) now serves all 9 setters. Deferred → #476 (the ssh-config preview claims
      options an earlier `Host *` overrides — `ssh -G` proves 2 of 3 values wrong; needs a real resolver +
      pattern matching), #477 (sparse cron shows 1 of 3 next runs — the ~4-year scan budget is shared across
      all n), #478 (CR-only line endings are one long line everywhere, not just in the CSV grid).
      **Verified clean, with what was run:** `CsvParser.formatRow`→`parse` round-trip over 11 nasty values
      (commas/quotes/`""`/embedded newlines/CRLF) — 0 failures; `CsvParser.parse` vs Python `csv` over 25
      inputs — 22 identical, 2 cosmetic blank-line diffs, 1 = #478; `CsvAlign` align/shrink properties — 27/27;
      `StructuredParser`/`XmlParser` caps — a 200k-node doc errors cleanly in ~85 ms building **zero** nodes,
      20k-deep nesting is refused (no `StackOverflowError`); impossible cron (`0 0 31 2 *`) terminates in 30 ms;
      `looksLikeWorkflow` — 11 cases incl. the YAML-1.1 `"on"`→boolean gotcha, nested/commented keys, and a
      bounded 64 KB head read; `previewGen` + FX-thread discipline identical across all 8 tree branches;
      `isXml()` excludes `.svg`. **Repros that FAILED:** `*/2` needing Vixie's `DOM_STAR` (croniter agrees with
      us); `CsvAlign` losing quoted content; unbounded node building; `isGithubActions()` costing a full
      `getText()`.
- [x] Debug/DAP audit (per-feature bug hunt) — 5 fixes, verified against **real debugpy 1.8.21 + node 22**.
      **Data loss first:** `BreakpointManager`/`BookmarkManager.reanchor` rebuild a **line-keyed map**, so two
      markers resolving to the same line meant `put` silently dropped one — and `restore`'s self-heal then
      **persisted** the loss. Trivial to hit: two breakpoints on **adjacent identical lines** (`});`/`});`) plus
      any external edit that shifts them — the upper one re-anchors down onto the line the lower one still
      exact-matches. Both lines still exist; one marker (and, for a bookmark, its **note**) is gone for good.
      The javadoc *documented* it as a feature ("Collisions dedup naturally via the map (last writer wins)") —
      but these aren't duplicates. Now each resolves against the lines still **free**, walked in stored-line
      order so the outcome can't depend on the caller's ordering (a persisted bookmark list is in *user* order).
      Also: **Java debug launches corrupted quoted program args** — `String.join(" ", args)` undid the very
      tokenization `ProgramArgs.tokenize` performed, so `"hello world" second` reached `main()` as **3** args
      while Run passed 2 (the collision `[hello world, second]` vs `[hello, world, second]` → one identical
      string proves the loss is irrecoverable at our boundary); python/js's `program(...)` sibling 25 lines below
      was always correct. **`debug.toggleExceptionBreakpoints` silently did nothing mid-session** while echoing
      success — `exceptionFilters` is read *only* by `initialized()`, so `DapManager`'s `if (client != null)`
      live branch wrote a field nothing would read again (proven against real debugpy: filters set up front →
      stops on the exception; toggled mid-session → runs straight through and terminates). And the
      **execution-line highlight painted the wrong file**: `highlightFrame` took `host.activeBuffer()` after an
      `openPath` that opens nothing when the frame's source isn't on disk (a dependency, or a CI-baked path) —
      and `setExecutionLine` also `jumpToLine`s, so it yanked the caret of the file you were reading to an
      arbitrary line; its sibling `applyInlineValues` already used `bufferForPath` correctly.
      **Shipped a feature that was 95% built:** logpoints + disabled breakpoints persisted, re-anchored, reached
      the adapter, and had gutter glyphs — but `setLogMessage`/`setEnabled` had **zero callers**, so both states
      were unreachable and `command.debug.editBreakpoint.desc` ("condition, log message") was a lie; Edit
      Breakpoint is now a 3-field form. Deferred → #473 (a breakpoint in a **closed** file is saved and shown
      again on reopen but never sent to the adapter — `collectBreakpoints` walks open buffers only), #474
      (Editora's own installed js-debug always loses to a VS Code copy — "newest wins" scrapes a version from
      the path and Editora's layout has none). Verified-clean / **repros that FAILED**: breakpoints wiped by a
      restore-before-load (`loadInto` is synchronous and precedes it on both open paths); watches leaking across
      projects (`setWorkspaceStateFile` precedes `init`); a stale `variablesReference` after resume (expanding
      one yields an empty node — cosmetic). Also **measured, not guessed**: persisting on every line-changing
      edit costs **0.215 ms** on a 49 KB store — ~0.6% of the FX thread while holding Enter, so it stays.
      Conditional breakpoints, run-to-cursor temp cleanup, adapter kill-on-dispose (`alive after dispose? false`),
      threading (no blocking call on FX; the `initialized` reader-thread deadlock genuinely avoided), and the
      jdtls bundle→restart ordering (now that #472 made `shutdownServer` work) all verified end to end.
- [x] LSP audit (per-feature bug hunt) — 4 fixes, driven against the **11 real servers installed here**.
      **The root cause was a raw NUL byte typed into the source.** `LspManager`'s session key was
      `serverId + "<NUL>" + root.toUri()` — a literal control character, not an escape — which made the whole
      file **binary to grep/rg** (they skip it silently; my own greps returned nothing, and the audit agent
      misread the key as `serverId + " " + root`). Under that cover, `shutdownServer` built its scan prefix as
      `serverId + " "` — **a space** — so `key.startsWith(prefix)` never matched and **`shutdownServer` was a
      complete no-op**. Its callers: disabling a server in Settings (the server kept running), and
      `restartServer` — i.e. *"toggling debug **restarts jdtls** so it reloads with the java-debug bundle"*
      (CLAUDE.md) never happened, so Java debugging silently didn't work until an app restart. Now one
      `SESSION_KEY_SEP` + `sessionKey`/`sessionKeyPrefix`, unit-tested against each other. Also: **a hung
      `initialize` had no timeout** and the pending queue was unbounded and never cleared on failure/dispose —
      each queued `didChange` captures the whole document, so ~1000 queued edits of a 1 MB file retained ~1 GB
      against `-Xmx2g`, with the loading bar spinning forever (measured by the audit); now `orTimeout` +
      `didChange` collapsing per uri + clear on every exit path. **A server that dies on its own was never
      detected** — the session stayed cached with `initialized=true`, so `isManaged()` kept the re-open guard
      shut and every request failed into an empty result while the status bar still named the server (now
      `process.onExit()` → drop from both maps). And **changing a server's command never applied**: the session
      key omits the command and `putCommand` only invalidated the detect cache, so the stale session was handed
      straight back and the old process leaked. Deferred → #468 (JSON/CSS/HTML advertise
      `documentFormattingProvider:false` but *do* format — needs `provideFormatter`), #469 (disabling a server
      strands its diagnostics), #470 (Problems' active-file sort vs symlinked paths), #471 (Find References is
      O(refs × document) on the FX thread). Verified-clean / **repros that FAILED**: two windows sharing one
      jdtls `-data` (both real jdtls initialized fine — the `.lock` wedge did not reproduce); `applyLspEdits`
      clamping a whole-document edit (drove taplo both with and without a trailing newline — both round-trip).
      **Hypothesis disproved:** Editora never declares `textDocument.formatting`/`documentSymbol` client caps,
      but an A/B of all 11 servers with Editora's real `initialize` vs a fully-declaring client showed **zero**
      difference in advertised providers. Clean: `LspPositions` (UTF-16 units), `SemanticTokensDecoder`,
      `DiagnosticMapper`/`DocumentSymbolMapper`, overlay clamping, didOpen/didChange pairing + monotonic
      versions, `whenReady` ordering, the stderr drain, `dispose()` → `killTree`.
- [x] Typst + MCP audit (per-feature bug hunt) — 9 fixes incl. one **security** issue, verified against real
      typst 0.15.0 and a real `McpServer` probed over loopback. **SECURITY: `mcp-endpoint.json` was written at
      the umask (0644) into a 0755 config dir** — and that bearer token is the *only* boundary on a tool
      surface that runs **any** registered command and reads/writes **any** path (both verified live against a
      running server). On macOS every standard account's primary group is `staff`, so `~` at 0750 doesn't stop
      another local user; on Linux `/home/user` is commonly 0755. Now 0600 + the dir 0700 (the codebase already
      writes secrets 0600 elsewhere), and `authorized()` uses `MessageDigest.isEqual` instead of
      `String.equals`. **The bigger lesson: Typst repeated the #460 Mermaid/Diagram bugs verbatim** — my own PR
      fixed the diagram siblings and left the third parallel implementation untouched: cached failures with no
      TTL and no `configure()` invalidation (so Install… → `reapplyToolSupport` → `refreshPreview` was a cache
      HIT on the stale "typst not found" — `InstallCoordinator`'s comment literally promises "→ preview lights
      up"), `command()` whitespace-splitting a Browse'd/installer-written path with a space, and `detect()`'s
      `exit != -1` false-positiving an npx wrapper. Plus Typst-only: the cache key omitted `fileDir`/`root`
      although `#import`/`#image` resolve **relative to them** (two projects' identical boilerplate `main.typ`
      served each other's render; editing an imported `conf.typ` never refreshed); export named the chooser's
      path though typst rewrites `report.png`→`report-1.png` **even for one page** (new `exportedFiles()`
      globs what was really written, and "exited 0, wrote nothing" is now a failure — the #460 lesson);
      `TypstMarkup.continuation` threw `NumberFormatException` out of the **Enter key filter** on a 20-digit
      list number (the Markdown sibling guards this *and says why in a comment*; the copy dropped it). MCP
      also: a JSON-RPC batch was answered 202-with-no-body (the client waits forever) → `INVALID_REQUEST`; the
      request body is capped. Deferred → #461 (preview cache bounds documents not pages — a 40-page doc
      retains ~570 MB vs `-Xmx2g`), #462 (compile errors show the UUID temp filename), #463 (closing the owner
      window stops MCP app-wide), #464 (stale endpoint file survives a crash), #465 (the throwaway `.typ` may
      trigger project-tree refreshes — repro FAILED on macOS, would fire on Linux inotify). Verified-clean by
      execution: MCP binds **strictly loopback** (a LAN POST is refused), the auth gate (401/405, no CORS on
      preflight so a browser cannot attach the token — DNS-rebinding gets same-origin but still can't guess
      it), malformed JSON → clean -32700 with no leak; typst's `page-{p}.png` naming is correct for single
      *and* multi page (no PlantUML-style surprise), the `-{p}` template is *required* (typst hard-errors
      without it), relative `#import`/`#image` + `--root` containment genuinely work, temp cleanup on
      success/failure/bad-exe.
- [x] Mermaid + Diagrams audit (per-feature bug hunt) — 8 fixes, verified against the **real CLIs installed on
      this box** (mmdc 11.16.0, graphviz 15.1.0, plantuml 1.2026.6, maid via npx). Headline: **PlantUML names
      its output after the DIAGRAM, not the input** — `@startuml myclassdiagram` writes `myclassdiagram.png`,
      but `DiagramRenderer` read back a fixed `diagram.<fmt>`, so (a) a valid named diagram rendered as bare
      `"render failed"` (identical to a broken one, since a successful plantuml run has empty stderr → the
      `Render.fail` blank branch) and (b) **export reported success while writing NO file** — `exportTo` only
      moved `if (r.ok() && isRegularFile(out))` but returned `r` regardless, and the temp dir was then deleted
      in `finally`. Now `producedFile()` finds what the tool actually wrote (the temp dir is single-use), and a
      missing output is an error. The `DiagramKind.PLANTUML` javadoc asserted the wrong assumption verbatim.
      Also: **render failures were cached forever** keyed on `sha256(source+theme)` — never the tool — and
      `configure()` never invalidated, so Install… → `reapplyToolSupport` → `refreshPreview` was a cache HIT on
      the stale error (fixed: `configure` clears on a tool/enabled change + a `FAILURE_TTL_MS` like
      `PreviewImageLoader`, which these classes "mirror" but had no TTL); **`detect`'s `exit != -1` rule
      false-positives for an npx wrapper** (npx always launches → maid "detected" on any machine with Node →
      live lint fired a ~6.5 s npx per pause; now a multi-token command requires exit 0); `command()`
      whitespace-split a Browse…-picked path with a space (now: an existing file is one token, else
      quote-aware `ProgramArgs.tokenize`); `setPaths` nulled the availability cache **unconditionally**, so
      every live-apply settings/theme change re-probed (~6.5 s) on the single thread shared with lint+export;
      `diagnose()` spawned maid on **every** failed render with no availability gate (5 fences, no mmdc → ~30 s
      of npx); `MaidOutput.collect` never read maid's real top-level **`warnings`** array. Deferred → #458
      (no cancellation of superseded renders — typing in a `.mmd` queues ~4 s Chromium spawns), #459
      (multi-`@startuml` renders only the first, silently). Verified-clean by execution: temp-file cleanup on
      success/failure/missing-binary (0 leaks), temp dirs are 0700, **no** concurrent-render collision (each
      render gets its own temp dir — the audit's own hypothesis, disproved), no argv injection (source always
      via temp file), `MaidOutput` vs real maid JSON, the lint overlay's out-of-range clamping, mmdc/dot flags
      vs the installed versions, LRU bounding, the DiagramImages theme-bit omission.
- [x] External Tools audit (per-feature bug hunt) — 8 fixes, two of them in the **shared** `ProcessRunner`:
      **the timeout was unenforceable** (stdout was drained *inline* on the caller, and `waitFor(timeout)` only
      ran after that drain hit EOF — which needs the child to exit; measured: `sleep 5` with a 1 s timeout
      returned at **5011 ms, exit=0**) and **stdin was never closed when `stdin == null`**, so anything that
      reads stdin (`grep`/`jq`/`sort`, an easy misconfiguration since StdinSource defaults to NONE) blocked
      forever → never closed stdout → the inline drain never returned → the single-thread
      `ExternalToolService` executor was **dead for the session** (verified: still hung at 8 s; now exits
      immediately). Both drains moved to side threads + `ProcessRegistry.killTree` on timeout + a 10 MB capture
      cap (a runaway `find /` could OOM the service thread, and `exec.submit` discards the Future so the Error
      vanished and the status spun forever — now also `catch (Throwable)`). **This affects every subprocess in
      the app** (git/mermaid/build tools/LSP+DAP detection/elevated save), all of which had an unenforceable
      timeout. Plus, in External Tools proper: **`applyResult` wrote stdout into `host.activeBuffer()` at
      *apply* time** — switch tabs during a 600 ms `black -` run and REPLACE_BUFFER overwrote an unrelated file
      wholesale, reporting success (now captures the target + its `docVersion`, the `requestLspCompletion`
      idiom); **`tokenize(expand(x))` tokenized user data** (`$FilePath$` = `~/My Docs/a.txt` → 2 argv;
      `'$FilePath$'` still broke on `~/Bob's Files/` *and* ate the apostrophe; an empty `$SelectedText$`
      vanished, shifting positionals → `grep file.txt` treated the file as the pattern and hung) — now the
      template is tokenized first and macros expand **per token** (IntelliJ's model, one macro = one argv);
      `rerunLast` held the `ExternalTool` instance so it re-ran deleted/disabled tools and pre-edit commands
      (now by name, re-resolved, + an `isEnabled()` guard in `run`); the Settings page snapshotted the tool
      list **in the constructor**, so a second window's save deleted the first's new tools (now reloads in
      `load()`); the `slug` was copied from `MacroService` **without its `slugClash` guard** (two tools → one
      `externalTool.run.<id>`, last-write-wins, one silently unreachable + its keybinding stolen); and a
      successful run with empty stdout reported `"<tool> failed: "` with a blank reason. Verified-clean:
      `ToolMacros.expand` (single-pass — no recursive re-expansion, `$$`, unknown `$X$`, null fields), the
      remote/SFTP gate (#426 shape — genuinely closed), the stdin writer thread (8 MB in 10 ms, broken pipe
      swallowed), `stripOneTrailingNewline` (exactly one, not applied to REPLACE_BUFFER), Simple-mode gating,
      the `externalTool.run.` prefix vs the static picker id.
- [x] Workspace audit (per-feature bug hunt: Projects / Notes / Local History / update check) — 6 fixes, all
      data-loss or intent-loss: **`PathKeys.findKeyByIdentity` accepted a `CONTENT_HASH` match as file
      identity**, so opening any file with identical bytes (a `cp`, a duplicated LICENSE, a monorepo's
      boilerplate `index.ts`) ran the rename re-key — `map.remove(keyA)` + `put(keyB)` + persist — **deleting
      the original's notes** (now gated on the candidate's file being *gone* from disk, which is what a rename
      actually is; verified both ways: rename still re-keys, copy no longer steals); **`HistoryRetention`
      pruned user-labelled revisions** (age *and* the per-file cap *and* the project budget — with autosave on,
      50 automatic revisions is hours, so a "before-refactor" label could die the same day; new `isProtected`
      exempts labels + the pre-delete capture); **`recordFor` was a read-modify-write across the async
      boundary** (the executor built the new list from the list as it was at *submit* time → two records for
      one key, or an autosave of two dirty buffers, dropped a revision / resurrected budget-evicted rows —
      `HistoryService.snapshot` now delivers just the `HistoryRevision` and `applyRecorded` folds it in on FX
      against the live list); **blob GC ran from a per-record callback** with an FX-snapshotted `liveHashes`,
      so a blob written but not yet indexed was deleted → an index row whose content is gone, rendered as an
      empty file *and* apply-able over the real one (now gated on an FX-confined `recordsInFlight == 0`);
      **`NoteManager.place` laundered RESOLVED → ORPHANED → ACTIVE** (a system observation overwrote a user
      decision, persisted); and **`compareVersions` ranked `1.0.0-rc1` above `1.0.0`** (raw last-segment string
      compare — `"0"` < `"0-rc1"`), so RC users never saw the GA (proper semver pre-release precedence now;
      shared with the plugin registry). Deferred → #453 (LINE notes capture no context → nearest-identical-line
      re-anchor), #454 (a >200-char note highlights only 200 — needs a `TextAnchor` schema bump), #455
      (>5000 occurrences → jumps up-file instead of orphaning). Verified-clean: `ProjectManager` (active/delete/
      `createOrGet` by normalized root), `WindowManager.reconcileOpenSet` (3 s debounce; traced the quit burst),
      `deleteProject` (right id; orphan blobs reclaimed by the next gc), `NoteAnchors.shiftOffset/shiftRange`,
      `NoteStore.mergePreservingOrder` (by UUID), the pre-delete capture, restore targeting (folder mode can't
      revert another file), `HistoryBlobStore` (temp+move, sharded, idempotent), index write atomicity,
      `UpdateCheck.isDue` (clock moved back = due) + `parseLatest` caps/HTTPS/UA.
- [x] Build Tools audit (per-feature bug hunt) — 7 fixes across the Maven/npm/Cargo/Go/Gradle framework:
      **`GradleTasks.parse` required `" - description"`**, so `gradle tasks --all` rows for
      description-less tasks were silently dropped (verified against **real Gradle 9.5.1 output**: 30→32 tasks;
      `noDescriptionTask`/`prepareKotlinBuildScriptModel` were lost while the status echoed the undercount as
      success) — now a whole-line name match, with bare section headers ("Rules", "Other tasks") excluded by
      the `-----` rule Gradle underlines them with; **`BuildTool.GRADLE.parse` builds a fresh
      `GradleActionsProvider` per detect** and detect re-runs on tab switch/focus/**every save**, so the ~90 s
      task enumeration was wiped by Ctrl+S (the coordinator now caches `loadedTasks` per root and re-applies in
      `applyDetected`); **`loadAllTasks` had no generation guard** (unlike `refresh()`) → switching projects
      mid-load merged project A's tasks into project B's tree; **the wrapper probe used `isRegularFile`, never
      `isExecutable`** → a non-+x `mvnw` (Windows clone / unzip; Maven's docs say `chmod +x mvnw`) won the
      preference and every build died `error=13 Permission denied` instead of falling back to `mvn`, and the
      **Windows wrapper was launched by bare name** (`mvnw.cmd` is neither on PATH nor resolved against the
      child's CWD → now absolute); **only `bun.lockb` was probed** so Bun ≥1.2's default `bun.lock` ran `npm`;
      a **malformed marker** showed "No build tool detected" in the tree (the stripe is visible *because* the
      marker exists — now shows `status.build.malformed`); and `runCustom` re-read `markerRoot` inside its
      prompt callback (NPE if the pom vanished meanwhile). Deferred → #451 (`RootResolver` accepts a
      *directory* named like a marker; shared with LSP, which needs the directory arm for `.terraform`/`.git`).
      Verified-clean: **no shell injection** via a parsed npm script / Maven profile id (pure `ProcessBuilder`
      argv, plus JDK≥21.0.3's `.cmd` arg validation); `BuildService.stop()` **does** tree-kill (the LSP orphan
      bug is not repeated); daemon stdout+stderr pumps; `refresh()`'s generation guard; `BuildOutputPanel`
      owner-routing (IdentityHashMap → no cross-tab interleave, tabs not user-closable mid-build); the
      stale-toggle drop + `sections.equals(rendered)` no-op; PomParser XXE + partial-pom tolerance;
      CargoProject virtual workspace; GoProject `go.work`; remote/SFTP gating.
- [x] TODO-highlighting audit (per-feature bug hunt) — 7 fixes, the top three in the code that **rewrites the
      user's source line**: `TodoComment.parse` swept a **block-comment terminator** into the description, so
      `withDescription` on a `/*  TODO: x  */` line emitted it back without the closer — an unterminated
      comment silently commenting out the rest of the file (new shared `TodoComment.closerStart`, honored by
      `parse` *and* re-appended by `TodoEdit.rebuild`; covers `*/` + `-->`); a **Markdown link**
      `[label](url)` after the keyword parsed as a `[tag]`, and the canonical re-emit injected a space that
      broke it (a `]` followed by `(` is never a tag now) — this fires on a plain "Mark Done" in a TODO.md;
      and **Reopen hardcoded "TODO"**, silently downgrading every FIXME/HACK/XXX ever marked done (mark-done
      destroys the keyword, so Reopen is now a submenu of the configured keywords, pushed from
      `applyHighlight`). Plus: `applyTodoLineEdit` returned bare on a read-only buffer (no status, no
      re-scan → looked broken; new `status.todo.readOnly` ×6) and on an out-of-range line; `todo.addPattern`
      quick-added with `caseSensitive=false` while every `defaults()` entry uses true; `jumpTodoMark`
      bypassed the `todoEnabled`/`largeFile` gates (a full FX-thread scan of a file showing no marks); and
      `TodoHighlightOverlay.redraw` wrapped the *whole* mark loop in one try/catch, so one stale
      out-of-range mark blanked every highlight for the frame (now per-mark + a length clamp).
      **Not reproducible — dropped:** the audit flagged user-regex ReDoS on the FX thread as CONFIRMED, but
      JDK 25's engine defeated every textbook pattern tried (`(x+x+)+y`, `(a+)+$`, `(a|aa)+$`,
      `([a-zA-Z]+)*$` — all sub-millisecond, raw `Pattern` too); `(.*a){25}` costs a flat ~300 ms whatever the
      input length, i.e. JIT warmup, not backtracking. Verified-clean: TodoScanner zero-length/CRLF/col
      round-trip/document order, TodoComment bounds, TodoPatterns.compile, TodoGrouping comparators,
      TodoService caps + generation guard, the stale-snapshot check, canvas discipline.
- [x] Macros audit (per-feature bug hunt) — 7 fixes, two of them core: **Backspace/Delete/arrows/Home/End
      were invisible to the recorder** (the area handles them natively, *no* bundled keymap binds them, and
      `isRecordableChar` rejects 0x08 — so neither hook saw them and `x Backspace y` replayed as `xy`; new
      `MacroStep.KEY` kind + the pure `MacroKey` codec (`S-DOWN`/`C-LEFT` carry modifiers, since the area acts
      on those too) + `KeyDispatcher.setKeyListener` at the unbound-key fall-through + `EditorBuffer.pressKey`
      re-dispatching a real event so the Backspace filters run); and **both capture hooks were scene-wide**
      (they are scene filters → they saw the palette's/find bar's own typing, recorded it as TEXT, and replay
      typed it into the document — new `setRecordTarget` gate + `EditorBuffer.ownsKeyTarget`). Plus:
      `onCommand`'s `macro.` prefix also swallowed `macro.run.*` (macro composition silently dropped —
      recursion is the player guard's job, not the recorder's); a rename keeping the slug (`build`→`Build`)
      **destroyed the keybinding** (`reset(oldId)` ran after `rebind(newId)` on the *same* id — now
      id-compared and reset-before-rebind); **slug collisions** (`my macro`/`my-macro`, any symbol-only name →
      `macro`) registered one `macro.run.<id>` twice, last-write-wins, shadowing a macro (now refused via
      `MacroService.slugClash` + `settings.macro.idExists`); `replayLastN` took an unbounded count (FX-thread
      freeze → `MAX_REPLAY_TIMES`); `run()` reported success for a replay the re-entrancy guard had dropped
      (`play` returns a boolean now); `runSaved` did not finalize an in-progress recording. Deferred → #449
      (nested-command record order, latent). Verified-clean: the `playing` guard's `finally`, replay never
      re-recorded, no assist double-application, persistence, multi-window broadcast, recorder lifecycle.
- [x] Markdown feature-gap pass 2 (2026-10) — text selection and partial copy in the preview
      (`editor/PreviewSelection*`); wiki links (`markdown/MarkdownWikiLinks` parser, one resolver `markdown/WikiTargets`
      for preview, exports, follow, completion, editing tools and lint `LINK003`), an in-memory Markdown link index
      per open project and a Backlinks tool window; link updates with Local History, other-window buffers and HTML
      paths; remote images Always / Ask / Never; PDF highlight, sup/sub and emoji (bundled Noto Emoji); styled alerts
      and definition lists in office and PDF exports; setext / task-box / bare-URL source styling
      (`markdown/MarkdownSourceStyles` over the highlight pass); unused pasted images trashed on save; palette
      keywords; snippet word triggers only alone on a line. Settings schema 121.
      **Left open:** grammar check and slide export (owner's choice); key bindings; the side preview has no zoom or
      Find and is not restored with the session; the wiki-link parser is quadratic in the links of one paragraph;
      partial-selection copy flattens nested lists and omits pictures; no Shift+Home/End in the preview selection;
      Backlinks lists saved files only.
- [x] Markdown feature-gap pass (2026-10) — the small and medium gaps from the same review: parse extensions for
      alerts, emoji, highlight, sup/sub, definition lists and math fences (`markdown/MarkdownAlerts`, `MarkdownEmoji`,
      `MarkdownMarks`, `MarkdownDefinitions`), rendered by the preview and every export; preview to the side / in a
      tab; completion for paths, anchors, reference labels, emoji, fence languages; link updates on rename/move
      (`MarkdownLinkUpdater`, bounded scan, no persistent index); heading breadcrumb and project heading picker;
      23 editing commands (lists, quotes, fences, tasks, footnotes, table move/sort, link tools, Paste as Markdown);
      formatter and heading numbering; 29 more lint rules (two default-off), severities, fix on save, project lint;
      status-bar word count; typewriter mode; self-contained HTML export. Settings schema 119.
      **Left open:** text selection in the preview, wiki links/backlinks, slide export, grammar check (out of scope);
      key bindings (owner's choice); the side preview has no zoom/Find and is not restored with the session; link
      updates give closed files no Local History entry and skip HTML `<img src>`; PDF writes emoji as shortcodes and
      highlight/sup/sub as plain text; inline snippet triggers still expand mid-sentence; completion-doc popup links.
- [x] Markdown review fix pass (2026-10) — 87-finding UI/UX + code review of the preview, editing commands, lint,
      source highlighting/structure and the HTML/DOCX/ODT exports, fixed in two waves. Shared pieces: one pure block
      scanner `markdown/MarkdownBlocks` (fences with container indent, indented code, YAML/TOML front matter, HTML
      comments and blocks, code spans) used by lint, fix, folding, outline, spell, list/table editing and link
      detection; parser-level math `markdown/MarkdownMath` used by the preview and every export; block-level preview
      reuse with a source-line map (`editor/MarkdownPreview`). Settings schema 118 (`wordWrapProse`,
      `markdownRemoteImages`, `markdownAssetsFolder`, TOC levels), WorkspaceState 15 (per-file preview zoom/divider).
      **Left open:** key bindings for Markdown/preview commands outside the Emacs keymap (owner's choice); inline
      snippet triggers that expand mid-sentence; relative images and unhighlighted code in exported HTML; links in
      the completion-doc popup; no `.markdownlint` file watcher; palette cannot find `Table: …` by "markdown";
      text selection in the preview; undoing an image paste leaves the file.
- [x] Markdown audit (per-feature bug hunt) — 7 fixes: **`MarkdownTable.blockBounds` threw at caret 0 of a
      doc starting with `\n`** (the `Math.max(0, caret-1)` clamp made `lastIndexOf` find the leading newline →
      `substring(1,0)`; it runs on *every* Enter/Tab in a Markdown buffer, so the keystroke was swallowed);
      **`splitCells` split on `\|`** (escaped pipes are content — `fromCsv` emits them by design, so a
      CSV-pasted table was corrupted by the next Tab; cells are now held unescaped internally, re-escaped on
      emit via `escapePipes`, widths measured on the escaped form, and `cellIndexAt`/`cellContentOffset` skip
      escaped pipes); **`OdtWriter.esc` passed C0 control chars into `content.xml`** (XML 1.0 forbids them
      even as numeric refs → an unopenable `.odt`; new `stripInvalidXml`, matching what POI already does for
      docx); **italic-over-bold unwrapped the bold** (`*` matched the inner asterisk of `**` → `*bold*`, not
      `***bold***`; new `partOfLongerRun` guard); **MD009 flagged hard line breaks** (2 trailing spaces =
      `<br>`, allowed by upstream's `br_spaces: 2` default — the fixer was deleting them; new
      `MarkdownLint.isHardLineBreak`, shared with `MarkdownLintFix`); **`---` under a list item read as a
      setext heading** (it's a thematic break per CommonMark; new `isParagraphStart` guard — it was polluting
      the Structure outline and generated TOCs); and **`deleteRow` parked the caret on the delimiter row**.
      Verified-clean: `MarkdownToc.slug`/`uniqueAnchor` (GitHub-compatible incl. CJK + the `-1`/`-2` counter),
      `parseSize` bounds, ragged-table add/delete column, `MarkdownLines` ordered-list continuation, MathSpans
      currency rejection, DocxWriter (POI sanitizes), lint directives, `MarkdownLintFix` idempotence.
- [x] Completion audit (per-feature bug hunt) — 7 fixes: **42 bundled snippets were unreachable by keyboard**
      (Tab-expansion scanned only `[A-Za-z0-9_]`, so `#inc`/`!`/`?xml`/`---`/`->` never matched; it now tries
      the whole non-whitespace token first, falling back to the identifier run); **the post-accept suppression
      never fired** (a boolean cleared in `Platform.runLater` ≈264 ms before the 280 ms debounce it gated —
      now stamped against a new `EditorBuffer.docVersion`, so it lasts exactly until the user's next edit);
      **ghost text spliced casings** (`APP` + `le` = `APPle` — `CompletionEngine.ghostSuffix` now accepts only
      a word cased like what was typed); **`rankCompare` violated the `Comparator` contract** (the "very close
      match" nudge read only operand `a` → non-antisymmetric, input-order-dependent ranking, plus a latent
      TimSort `IllegalArgumentException`); **`MatchHighlighter` indexed a lowercased copy** (`toLowerCase`
      isn't length-preserving — "İ" → 2 chars — so ranges drifted and could overrun the label the popup cell
      substrings); and **two async staleness gaps** (auto-import `additionalTextEdits` applied blind after the
      resolve round-trip; the LSP completion guard trusted caret equality, which an edit can restore).
      Deferred: honoring an LSP item's own `textEdit.range` on accept (a server whose trigger char is part of
      its insert text — phpactor's `$` — yields `$$user`), and offering non-identifier snippet prefixes in the
      *popup* (needs a per-item replace range).
- [x] Update notifications — checks GitHub `/releases/latest` on startup (once/day, throttled via
      `Settings.lastUpdateCheckEpoch`), gated by `Settings.updateCheck` (default on). Pure `update/UpdateCheck`
      (parseLatest / normalizeVersion / isNewer via `PluginInstaller.compareVersions` / isDue) + `update/UpdateService`
      (daemon HTTPS GET reusing `PluginRegistry.readCapped`/`isHttps`, `Platform.runLater` Outcome). Surfaces:
      a status-bar "Update: X.Y.Z" segment (`update.openDownloadPage` opens the release page + dismisses the
      version via `Settings.dismissedUpdateVersion`), an About-dialog "Update available" link, and the manual
      `help.checkForUpdates` command; `view.toggleUpdateCheck` + Settings → Workspace → Updates. Drafts/prereleases
      ignored. `AppInfo.GITHUB_REPO`/`LATEST_RELEASE_API`/`RELEASES_PAGE`. Schema 76→77 (additive ×3). i18n ×6.
      Covered by `UpdateCheckTest` (pure) + `UpdateNoticeFxTest` (segment/dismiss/commands, real window).
- [x] Consolidated the five build-tool output consoles into one shared tabbed **Build Output** window — Maven/
      npm/Cargo/Go/Gradle previously each registered a separate console tool window (5 stripe buttons + 5
      Settings → Tool Windows rows); now one `BuildOutputPanel` (a `TabPane`, id `buildOutput`, `Icons::terminal`)
      owned by `MainController`, with one `BuildToolPanel` tab per tool created on first run (owner-routed:
      `started(owner, toolName, …)` makes/selects the tab, `appendOutput/finished/failed` route to that tool's
      console — two concurrent builds get their own tabs, no interleaving). Removed the per-tool `tool.<id>Output`
      commands + `buildConsoleWindows` map; added `tool.buildOutput`; repurposed `toolwindow.buildOutput` i18n to
      a plain "Build Output" (×6). The per-tool **tasks** windows are unchanged. Covered by `BuildOutputPanelFxTest`
      (tab routing) + `BuildOutputWindowFxTest` (window-level) + `BuildCoordinatorFxTest` (shared-panel ctor).
- [x] Copy/cut current line on empty selection (VS Code `editor.emptySelectionClipboard`) — with no
      selection, `edit.copy`/`edit.cut` act on the whole current line (Cut is one undoable step; last-line cut
      takes the preceding newline so no blank line is left). `EditorBuffer.copyCurrentLine`/`cutCurrentLine`;
      gated by `Settings.copyLineWhenNoSelection` (default on, schema 75→76); Settings → Editor checkbox +
      palette `view.toggleCopyLineWhenNoSelection`; i18n ×6; covered by `CopyLineNoSelectionFxTest`.
- [x] Expert mode — a per-window focus mode like Zen but lighter: it strips only the surrounding window
      chrome (toolbar/tab bar/breadcrumb/tool stripes + whitespace guides) and keeps the whole editor view
      (line numbers, status bar, minimap, column ruler, current-line highlight). Mirrors Zen end-to-end:
      `WorkspaceState.expertMode` (+ `preExpertToolWindows`), a floating "E" exit button (`Icons.expert()`,
      `.expert-exit`), command `view.toggleExpert` (`C-c C-e`), a Settings → Interface → Modes checkbox, and
      i18n ×6. `Chrome` gained a `focusMode` (= zen || expert) param for the items both hide (toolbar/tab
      bar/breadcrumb/tool stripes/whitespace), while `statusBar`/`lineNumbers`/`columnRuler`/`lineHighlight`/
      `minimap` stay keyed on the real `zen` flag so Expert keeps them; the two modes are mutually exclusive.
      Covered by `ChromeTest` (the truth table) + a new `ExpertModeFxTest`. A `--expert` launch flag (mirroring
      `--zen`) threads through `WindowManager.launch`/`buildWindow` → `MainController.startup`.
- [x] Build tools → IntelliJ-style tasks tool windows — replaced the per-tool main-toolbar icons with a
      dedicated tool-window stripe per build tool (Maven/npm/Cargo/Go/Gradle), shown when the marker file is
      detected. New `ui/BuildActionsTree` (a `ToolWindowContent`: a mini icon toolbar — Run/Reload/Stop/Run
      custom…, plus Gradle's "Load all tasks…" — over a `TreeView` of the provider's sections; task leaves run
      on double-click/Enter, toggle leaves re-query the provider). The streaming output moved to a separate
      per-tool console window (`tool.<tool>Output`, auto-opens on a run); `tool.<tool>` now opens the tasks
      window. The searchable actions popup is kept for the palette (`<tool>.showActions`), now shown centered
      (no toolbar anchor). Removed `setupBuildToolButtons`/the FXML `buildToolsSeparator`. No framework change
      (still `BuildTool`/`BuildActionsProvider`/`BuildService`); new `buildtree.*` + `toolwindow.buildOutput`
      i18n. *Deferred: run/debug configurations, richer per-section grouping (e.g. Maven Dependencies).*
- [x] GitHub Actions workflow preview — a workflow YAML (detected by content: top-level `on:` + `jobs:`)
      renders a plain-English digest instead of the generic YAML tree: triggers (with a `schedule:` cron
      decoded via the cron engine), then each job's runner/needs/if + ordered steps. Pure `ghactions/`
      core (`GithubActions` sniff + `Workflow` parser, reusing the existing YAML + cron support);
      `editor/GithubActionsPreview` renders into the shared self-scrolling tree host (its branch precedes
      the structured YAML branch so it wins; off → YAML tree). On by default; `Settings.githubActionsPreview`
      (schema 74→75). No new dependency. *Deferred: a workflow⇄YAML-tree toggle, composite `action.yml`,
      docker-compose / k8s YAML dialects next.*
- [x] systemd / SSH-config / Dockerfile previews — three more config-file 3-mode previews that decode into
      English. **systemd** (`.service`/`.timer`/…): per-directive glosses + a `.timer`'s `OnCalendar=`
      decoded to English + next run times (shorthands + `On*Sec=` monotonic timers via time-span decode);
      pure `systemd/` core (`SystemdUnit`/`SystemdCalendar`/`TimeSpan`/`SystemdDescribe`). **SSH config**: a
      per-`Host` connection summary + option glosses; pure `sshconfig/` core. **Dockerfile**: a per-stage
      digest (base image, ports, workdir, user, entrypoint/cmd, healthcheck, step count); pure `dockerfile/`
      core. All render into the shared self-scrolling tree host; snapshot Export-to-PDF/Print for free. On
      by default; `Settings.systemdPreview`/`sshConfigPreview`/`dockerfilePreview` (schema 73→74). No new
      dependency. *Deferred: systemd second-granularity next-runs + `.network`/`.link` specifics, ssh
      `Match` criteria eval + Include resolution, Dockerfile ARG-substitution in image names.*
- [x] fstab mount preview — an `/etc/fstab` file (already syntax-highlighted) gets the 3-mode preview: each
      line decoded into English (device spec — UUID/LABEL/path/CIFS/NFS —, mount point, filesystem, the
      comma-separated options, and the fsck/dump columns); a malformed line (too few columns, non-numeric
      dump/pass) turns red. Pure `fstab/` core (`Fstab` parser + `FstabDescribe` option dictionary),
      unit-tested; `editor/FstabPreview` renders into the shared self-scrolling tree host; snapshot
      Export-to-PDF/Print for free. On by default; `Settings.fstabPreview` (schema 67→68). No new
      dependency. *Deferred: btrfs subvolume tree, per-option man-page links, a mount-vs-running-mounts diff.*
- [x] Crontab schedule preview — a `crontab`/`*.cron`/`cron.d/*` file (already syntax-highlighted) gets the
      3-mode preview: each schedule decoded into English (`30 2 * * 1-5` → "At 02:30, Monday through
      Friday"), the next fire times, `@reboot`/`@daily`/… macros, and a red field-error for a malformed
      line. Pure `cron/` core (`CronExpression` with the Vixie DOM/DOW OR-rule + `Crontab` parser),
      unit-tested; `editor/CrontabPreview` renders into the shared self-scrolling tree host; snapshot
      Export-to-PDF/Print for free. On by default; `Settings.crontabPreview` (schema 65→66). No new
      dependency. *Deferred: seconds/year 6-field cron, `L`/`W`/`#` (Quartz) modifiers, a 24h×7d heat-grid
      view, timezone-aware next-run display.*
- [x] XML tree preview — `.xml` joins the structured-data preview with a collapsible DOM tree (tags +
      attributes + text, text-only elements inlined). A *faithful* DOM model, not an XML→JSON shoehorn.
      Parsed off-thread with the JDK DOM parser (no new dependency), XXE-hardened like `PomParser`. New pure
      `structured/XmlNode`/`XmlParser` (unit-tested, incl. XXE-blocked) + `editor/XmlTree`; reuses the
      structured host + the same `Settings.structuredPreview` toggle. `.svg` still renders as an image
      (excluded); `.xhtml` still uses the browser preview. *Deferred: dialect renderers (RSS/Atom feed view,
      like OpenAPI for JSON), attribute/text search. Third of the reuse-existing-deps cluster (SVG, PDF, XML
      done; next: Excel/ODS via POI, font specimen, archive contents).*
- [x] PDF viewer — `.pdf` files open in a read-only page viewer (PDFBox-rasterized, already a dependency)
      instead of the hex viewer: ◀/▶ page nav + zoom (fit/actual/Ctrl+wheel). Pages rasterized one at a time
      off the FX thread on a single daemon thread (PDDocument isn't thread-safe), so only the current page's
      texture is held. New `ui/PdfViewerPane implements TabContent` (mirrors `ImageViewerPane`); routed in
      `openPath` before the hex fallback + round-tripped through session restore/`tabPath`. Local + remote
      (SFTP); 128 MB cap. No new dependency. *Deferred: continuous page scroll, page-jump field, text
      selection/search, password-protected PDFs. Second of the reuse-existing-deps preview cluster (SVG done;
      next: Excel/ODS via POI, XML tree, font specimen, archive contents).*
- [x] SVG image preview — `.svg` files stay editable XML (highlighting + LSP) but gain a rendered-image
      preview in the 3-mode view; edit source → re-render live. Rasterized off-thread via the already-bundled
      JSVG (`PreviewImageLoader.rasterizeSvg`, no new dependency), cached by source hash, zoom re-fits. New
      `editor/SvgImages` (mirrors `MermaidImages`/`DiagramImages` but in-process) + `EditorBuffer.isSvg()`/
      `hasSvgPreview()` + a `scheduleRenderPreview()` branch. On by default; `Settings.svgPreview` (schema
      64→65). *Deferred: export-as-PNG from the preview, checkerboard backdrop for transparent SVGs. First
      of the "reuse-existing-deps" preview cluster — see PDF/Excel/XML-tree/font/archive next.*
- [x] Structured-data preview (JSON/YAML/TOML tree + OpenAPI/Swagger docs) — `.json`/`.yaml`/`.toml` files
      get the 3-mode preview (like Markdown): a collapsible, type-colored data tree rendered off-thread; a
      JSON/YAML doc detected as an OpenAPI 3 / Swagger 2 spec renders as browsable API docs instead
      (endpoints + method badges + params/responses + schemas), with a tree ⇄ docs toggle
      (`structured.toggleView`). New pure `com.editora.structured`
      (`StructuredNode`/`StructuredParser`/`OpenApiModel`/`OpenApiParser`, all Jackson-contained,
      unit-tested) + `editor/StructuredTree`/`OpenApiDoc` (self-scrolling, hosted the CSV-grid way so the
      `TreeView` keeps virtualization). Render-branch model (no coordinator, like Markwhen); 50k-node cap.
      On by default; `Settings.structuredPreview` (schema 63→64). Adds jackson-dataformat-yaml + snakeyaml
      2.4 (both real JPMS modules, no moditect). *Deferred: GeoJSON map (offline vector plot),
      jump-from-tree-to-source, per-file view persistence, expand/collapse-all, editing.*
- [x] Diagram-as-code preview (Graphviz DOT + PlantUML) — `.dot`/`.gv` and `.puml`/`.plantuml` files get
      the same 3-mode preview as Markdown/Mermaid, rendered off-thread via the external `dot`/`plantuml`
      CLIs (both PNG-native, no headless browser) and cached by source hash; zoom resizes the image and a
      diagram exports to SVG/PNG/PDF. New generic, Mermaid-independent seam: pure `com.editora.diagram`
      (`DiagramKind`/`DiagramRenderer`/`DiagramService`) + `editor/DiagramImages` (async cache mirroring
      `MermaidImages`) + `ui/DiagramCoordinator`. Authored `dot`/`plantuml` TextMate grammars +
      `LanguageRegistry`/`GrammarRegistry`/`Commenter`/`FoldRegions` entries. On by default, self-gating on
      detection; `Settings.diagramSupport`/`dotPath`/`plantumlPath` (schema 62→63). *Deferred: PlantUML
      `@start/@end` folding, a themed (dark) render, live linting, and the browser-raster tools (D2,
      WaveDrom) — next up in the diagram-as-code section.*
- [x] Typst document preview — standalone `.typ` files get the same 3-mode preview as Markdown, rendered
      off-thread via the external `typst` CLI as a **multi-page** stack (one image per page). Its own seam
      (not a `DiagramKind`, since a document paginates): `com.editora.typst`
      (`TypstRenderer`/`TypstService`) + `editor/TypstImages` (async page-list cache with retain-last-image
      so live editing doesn't flicker) + `ui/TypstCoordinator`. Compiled with `--root` = the file's folder
      so relative `#image`/`#import` resolve. Native PDF export + PNG/SVG + paginated print. Authored
      `source.typst` grammar + `LanguageRegistry`/`GrammarRegistry`/`Commenter`/`FoldRegions`/`FileIcons`
      entries. On by default, self-gating on detection; `Settings.typstSupport`/`typstPath` (schema 66→67).
      **Editing parity with Markdown:** Enter list continuation (`-`/`+`/`N.`) + empty-marker exit/backspace,
      the floating selection format bar (bold `*`/emph `_`/raw `` ` ``/link/bullet/heading), right-click
      Format items, and `typst.*` palette commands — via the pure `com.editora.typst.TypstMarkup` (headings
      `=`, `#link("url")[…]`, list markers excluding `*`), reusing the shared inline-wrap/bullet cores.
      Preview is gated `!hugeFile` and caps the stacked pages at 40 (a "… N more pages" note; export/print
      use all). **Multi-file projects resolve:** the throwaway input is written in the file's own folder (so
      relative `#image`/`#import` resolve as on disk) and `--root` is the nearest `typst.toml` ancestor, else
      the active Editora project root when the file is inside it, else the file's folder (`RootResolver`, the
      LSP idiom; injected via `EditorBuffer.setTypstRootResolver` + `TypstCoordinator`) — so a doc deep in a
      project can `#import "/template.typ"` above its folder. Local files only — a remote/SFTP doc falls back
      to an isolated temp root, so a self-contained one still renders. **Inherent typst constraints
      (documented, not bugs):** `@preview` packages need a network fetch (offline → the doc errors in the
      preview); refs that escape the resolved root are blocked by typst's sandbox; an untitled buffer can't
      resolve any relative ref; uninstalled fonts fall back. **Editor conveniences shipped:** bundled
      snippets, `#table` insert (grid picker), `#outline()`/TOC insert, image paste/drop/drag → `assets/` +
      `#image("…")`, and preview → PNG/SVG export (native `typst -f`). **In-app typst-CLI installer shipped:**
      Settings → Typst **Install…** (+ `install.typstCli`) downloads the typst binary from GitHub releases
      (added `.tar.xz` extraction via `tar -xf`; archive id `typst-cli` distinct from the tinymist server's
      `typst`), applies it to `Settings.typstPath`, and re-detects — end-to-end verified against typst 0.15.
      *Deferred: a ppi/quality setting; **click-in-preview → jump-to-source** (infeasible on the raster
      preview — needs tinymist's websocket preview protocol + a `javafx.web` host Editora doesn't ship); and
      the generic "CLI → paginated image" seam (gnuplot, asciidoc-via-PDF).*
- [x] Typst language server (tinymist) — the 22nd LSP server: completion, hover, go-to-definition,
      find-references, document-symbol outline, push diagnostics (Problems window + squiggles), and Format
      Document for `.typ` files, complementing the rendered preview. One `ServerDef` in `LspServerRegistry`
      (`tinymist lsp`, root markers `typst.toml`/`.git`) + the served `typst` language id + a Settings
      enable/command pair (data-driven LSP page) + an install-catalog binary archive entry (tinymist GitHub
      releases) so Settings → LSP + the editor banner offer a one-click install. Live-verified: `tinymist lsp`
      answers `initialize` advertising completion/hover/definition/references/symbols/formatting/semantic
      tokens (tinymist 0.15.2). `Settings.typstLspEnabled`/`typstLspCommand` (schema 72→73). Supersedes the
      Typst preview's deferred "live linting / autocomplete". *Deferred: bundled `snippets/typst.json`.*
- [x] CSV/TSV grid preview moved into the editor as an IntelliJ-style Editor/Split/Preview view (mirroring
      the Markdown preview), replacing the bottom `csvGrid` tool window. The floating top-right toggle drives
      Editor (source), Split (source + live grid), and Preview (grid only); the mode is remembered per file.
      The grid keeps everything — header-row toggle, type profiler, sort/filter, ragged-row diagnostics,
      in-cell editing, click-to-jump, and PDF/Excel/ODS/print exports. Reuses `EditorBuffer`'s existing
      `MarkdownViewMode` machinery (a CSV buffer now reports `hasPreview()` once its grid is injected via
      `setCsvPreviewNode`); one `CsvGridPanel` per buffer; the `tool.csvGrid` command was retired.
      *Deferred: editor↔grid scroll-sync in Split (the grid scrolls independently; click-to-jump bridges it).*
- [x] Maven support — a toolbar icon (shown only when a pom.xml is detected for the active file/project)
      opens an IntelliJ-style actions popup: the standard lifecycle phases, the pom's declared profiles
      (checkable, composing with a run via `-P<id>`, marking any `activeByDefault` one), and each declared
      plugin's explicitly-bound `<executions>` goals as `<prefix>:<goal>` rows via Maven's own plugin-prefix
      convention — plus a "Run custom goal(s)…" freeform prompt. New pure `com.editora.maven` package
      (`PomModel`/`PomParser`/`MavenPluginPrefix`/`MavenLifecycle`/`MavenExecutable`/`MavenArgs`) parses
      pom.xml directly with the JDK's own XXE-hardened DOM parser (no new dependency, no
      `mvn help:effective-pom` shell-out); profile-scoped plugins nest under their own profile once
      checked. `MavenService` mirrors `RunService`'s streaming shape; runs prefer the project's `./mvnw`
      wrapper, falling back to `mvn` on PATH (or a Settings override), streaming to a default-hidden Maven
      console tool window. `Settings.mavenSupport` (default on, schema 61→62) + Simple-Mode/remote gating;
      also adds `OverlayHost.showBelow(...)` (mirroring `positionAbove`) for anchoring a popup below a
      top-of-window toolbar button. *Deferred: full effective-pom resolution (default-lifecycle bindings,
      parent inheritance, `<pluginManagement>`), a persistent run-configuration list.*
- [x] Build-tool framework + npm — generalized the Maven integration into one tool-agnostic
      `com.editora.build` framework (`BuildTool` enum, `BuildActionsProvider`/`BuildAction` model,
      `BuildService`, `BuildExecutable`, `OutputStyle`) driving a reusable `ui/BuildCoordinator` (one instance
      per tool: its own toolbar button, actions popup, streaming console, and `<tool>.*` commands). Maven was
      refactored onto it with no behavior change (the pure `maven/PomParser`/`PomModel`/… stay), and **npm**
      was added: a toolbar icon (shown only when a `package.json` is detected) whose popup lists every
      `scripts` entry (run portably as `<pm> run <name>`) plus common tasks (`install`; `ci` for npm), using
      the package manager detected from the `packageManager` field or the lockfile (npm/yarn/pnpm/bun). Pure
      `NpmProject`/`NpmPackageManager`/`NpmActionsProvider` parse `package.json` with the existing Jackson
      (no new dependency, no `module-info` change). `Settings.npmSupport`/`npmCommand` (default on, schema
      65→66); the Settings → Languages & Tools → **Build Tools** page is data-driven (one section per tool);
      palette gating is generic (per-tool ids). Adding the next tool (Cargo/Go/Gradle) is a new `BuildTool`
      constant + provider + icon + Settings fields + i18n — no `MainController`/coordinator change.
      *Deferred: Cargo, Go, Gradle (each its own follow-up); clickable console links stay Maven/JVM-only.*
- [x] Cargo, Go, and Gradle build tools — three new `BuildTool` constants on the framework, no
      `MainController`/coordinator change. **Cargo** (`Cargo.toml` via `TomlMapper`): the standard subcommands
      (build/run/test/check/clean/doc/bench/update/clippy/fmt) + additive `run --bin X`/`run --example Y` from
      `[[bin]]`/`[[example]]` (a virtual `[workspace]` → static only) + a `--release` `Toggle`; runs `cargo`.
      **Go** (`go.mod`/`go.work`): static subcommands over the whole module (`build ./...`, `test ./...`, `vet`,
      `fmt`, `mod tidy`/`download`, `generate`, `clean`, `install`); the `go.mod` module line is the label;
      runs `go`. **Gradle** (`build.gradle[.kts]`/`settings.gradle[.kts]`): the DSL can't be statically parsed,
      so static common tasks (build/clean/test/assemble/check/jar/run/bootRun) + the framework's "Run custom…"
      + an on-demand **Load all tasks…** popup action that runs `gradle tasks --all` on a short-lived process
      (pure `GradleTasks.parse`) and repopulates the popup in place (a new `BuildActionsProvider.addLoadedTasks`
      hook + a non-closing secondary popup action + `BuildTool.taskLoadLabel()`/`loadTasks()`); prefers the
      project's `./gradlew` wrapper, else `gradle`. Pure `CargoProject`/`CargoActionsProvider`/`GoProject`/
      `GoActionsProvider`/`GradleTasks`/`GradleActionsProvider` (all unit-tested). `Settings.{cargo,go,gradle}
      Support/Command` (default on, schema 66→67→68→69, additive-identity); Icons vendored from Simple Icons
      (Rust/Go/Gradle, CC0). **No new dependency / `module-info` change** (Cargo rides the existing TOML mapper;
      Go/Gradle are static + a regex). *Deferred: a `--release`-only subset for Cargo (the global toggle can
      combine with `fmt`/`update`); a per-root cache for Gradle's loaded tasks; PlantUML-style block folding;
      clickable console links stay Maven/JVM-only.*
- [x] Clickable links in the Markdown preview — a rendered link shows a hand cursor and opens in the
      system default browser on click (previously inert). `MarkdownRenderer.renderDocument` gained an
      overload taking an optional click handler, threaded through the block/inline render chain
      alongside `baseDir`; only the live interactive preview wires one — print/PDF and the
      hover/completion-doc popups keep the no-handler path.
- [x] Auto Close Tags (VS Code parity) — typing the `>` completing an HTML/XML open tag inserts
      `</name>` after the caret. Pure/unit-tested `editops/TagAutoClose` (one forward pass over a
      bounded pre-caret window; quote state tracked only inside tags so apostrophes in text and
      `>`/`<` inside closed attribute strings can't derail it; skips closers, `/>`, doctype/comment/PI,
      HTML void elements). Wired into `EditorBuffer.applyAutoCloseTyped` so the live key filter and
      macro replay share it; `Settings.autoCloseTags` (default on, schema 51→52) + Settings → Editor
      checkbox + palette `view.toggleAutoCloseTags`.
      *Deferred: `</` closing-tag name completion, JSX/TSX.*
- [x] Auto Rename Tag (VS Code parity) — editing an HTML/XML tag name mirrors the rename onto the
      paired open/close tag, per keystroke. Pure/unit-tested `editops/TagRename`: the pre-edit (old)
      name is reconstructed by reverting the change, then the pair is found by same-name depth counting
      over a single forward lex — only old-name tags participate, so real-world HTML's unclosed
      optional-close tags (`<li>`/`<p>`/…) can't misalign the match (v1 paired positionally and any
      unclosed tag suppressed the mirror) — comments/CDATA/doctype/PI/quoted attrs/self-closing skipped,
      HTML void + raw-text elements handled; half-typed new tags never rename the wrong closer.
      Wired in `EditorBuffer` on the immediate `plainTextChanges` pulse (html/xml only, off in
      large/huge files, suppressed during undo/redo); `Settings.autoRenameTag` (default on, schema
      50→51) + Settings → Editor checkbox + palette `view.toggleAutoRenameTag`.
      *Deferred: JSX/TSX tags, surviving a fully-emptied tag name (retyping from `<>` loses the link),
      single-undo-step mirroring (the user edit + mirror are two undo entries).*
- [x] String manipulation commands (the JetBrains String-Manipulation plugin family, P1) — case-style
      conversions on the selection/identifier at the caret (camelCase/PascalCase/snake_case/
      SCREAMING_SNAKE_CASE/kebab-case/dot.case + Cycle Case Style + Swap Case) and whole-line transforms
      on the selection/whole file (sort asc/desc — natural numeric order, case-insensitive — sort by
      length, reverse, shuffle, remove duplicate/empty lines, trim trailing whitespace). Each its own
      palette command; one filterable picker `Edit: String Manipulation…` (`C-c x`). Pure/unit-tested
      `editops/StringCase` + `editops/LineTransforms`; single undoable edit, result re-selected.
      *Deferred (P2/P3): ~~JSON/HTML escape/unescape + URL/Base64/unicode-escape encode/decode~~ (done:
      `editops/TextCodecs`, every selection), Java/XML string escapes, diacritics→ASCII, align-by-separator,
      ~~keep/remove lines matching a pattern~~ (done: `edit.keepLines`/`edit.removeLines`), ~~increment numbers
      across multi-carets~~ (done: `editops/NumberAtCaret`, `C-u N` repeats), number sequences, case-op
      multi-caret fan-out.* Also added: case-sensitive and unique line sorts.
- [x] Plain-text developer formats — syntax highlighting for unified diffs (`.diff`/`.patch`, green/red
      added/removed lines via new `.text.diff-*` semantic classes), Makefile (`Makefile`/`GNUmakefile`/`.mk`),
      justfile, Protocol Buffers (`.proto`), GraphQL (`.graphql`/`.gql`), and `.gitattributes`
      (+ `.git/info/attributes`); a dedicated Java `.properties` grammar (Unicode escapes, `:` separator,
      `\`-continuations) replaces the INI borrow. Proto/GraphQL fold + auto-indent as brace languages;
      comment toggling wired for all. Grammars vendored MIT from shiki tm-grammars (diff/make/proto/graphql/
      just); properties/gitattributes written in-house.
      *Deferred: LSP servers (buf / graphql-lsp), Makefile forced-tab indent for brand-new files (existing
      files detect tabs).*
- [x] "Open this .patch in the diff viewer" — a right-click "Open in Diff Viewer" item (shown only for a
      `.patch`/`.diff` file) parses the buffer's own unified-diff text and opens its first file-section as a
      read-only structured diff (side-by-side, word-level highlighting, prev/next-change nav) instead of just
      syntax-highlighted diff text. New pure/unit-tested `diff/PatchParser` (the reverse of `PatchWriter`)
      reconstructs each file's old/new line sequences — tolerant of a bare `diff -u` file, a git `diff --git`
      preamble, several files back to back, `/dev/null` add/delete sides, and a "\ No newline at end of file"
      marker — then feeds them straight back into the existing `DiffEngine` pipeline. Palette-only
      `diff.openPatchFile`; a multi-file patch shows a status note and just the first file (v1 scope).
- [x] Sample corpus for manual feature testing — a curated, feature-organized `samples/` folder (syntax per
      language, folding, indent, markdown, mermaid, todo, spell, search, editorconfig, http, log, diff,
      encodings) with a `README.md` manifest. `SamplesCorpusTest` guards manifest↔files sync + core-language
      coverage; large/perf inputs are generated by `java scripts/GenSamples.java` (git-ignored); a scoped
      `.gitattributes` preserves the encoding/EOL/conflict-marker bytes.
      *Deferred: a richer perf-generator, optional per-feature automated assertions beyond the manifest guard*
- [x] Server log viewer — `.log` files get level highlighting (ERROR/WARN/INFO/DEBUG/TRACE, inline +
      size-independent left-edge bar), **Follow tail** (`tail -f`, floating toggle, auto-scroll), **open-the-
      tail** for huge logs (read-only, last N MB), and **live level + regex filtering** (filter-as-you-type;
      regex with a literal-substring fallback; stack traces inherit their record's level). Detects
      Logback/Log4j/JUL/syslog/nginx/structured/zerolog + access-log status. Logs open in View mode. On by
      default (Settings → Editor → Logs; `View: Toggle Log Viewer`); palette `Log: Toggle Follow` /
      `Filter by Level` / `Filter by Pattern` / `Clear Filter` / `View as Log`. Later: a hide pattern (a record
      by its first line, other lines one by one), Match Case, match highlighting, a time limit on slow patterns,
      default keys for Focus Filter / Toggle Follow, Next/Previous Problem through warnings and errors.
      Log: Open Log Stream… shows `docker`/`kubectl`/`journalctl`/`ssh tail -F`/any command as a live log tab.
      Timestamps read as times (`LogTimes`): Go to Time…, Filter by Time…, Show From/Up To Caret Line.
      Log: Summarize opens a Markdown report: levels, records over time, repeated messages, silences.
      Log: Merge Logs… shows several logs as one, by time, lines tagged with their file.
      *Deferred: following a merged log, a dedicated Logs tool window, a time ruler/slider,
      remembering the time range across sessions*
- [x] Markdown support improvements — preview **CommonMark extensions** (YAML front matter, footnotes,
      heading anchors, `++inserted++`); **heading outline** in the Structure tool window; **Markdown lint**
      (squiggles + tool window; `View: Toggle Markdown Lint`, on by default — now a wider markdownlint rule
      set with per-rule config, inline `markdownlint-disable` comments, `.markdownlint.json` discovery,
      scrollbar/minimap overview stripes, and `Markdown Lint: Fix Issues` auto-fix); **image paste & drag-drop**
      (into a sibling `assets/` folder); **smart link paste** (URL over a selection → `[sel](url)`); **table
      cell navigation** (Tab/Shift-Tab between cells, Enter adds a row, reflow); **LaTeX math** via
      JLaTeXMath (inline `$…$` + display `$$…$$` in the preview and PDF, off by default — `View: Toggle Math
      Rendering`); and **Export to HTML** (`Preview: Export to HTML`, standalone self-contained file).
      *Deferred: inline-math in PDF/print, live Mermaid in exported HTML, full base64 image embedding in HTML*
- [x] TODO / highlight patterns (IntelliJ-style) — configurable regex patterns (TODO + FIXME by default,
      each with a color) highlighted wherever they match in the editor, and listed in a **TODO** tool
      window (`M-g o`) grouped by file (scans the open project's tree, else the open files; double-click to
      jump). On by default; add/edit/remove patterns in Settings → Editor → TODO Highlighting; commands
      `tool.todo` / `todo.refresh` / `todo.addPattern` / `view.toggleTodoHighlight`
- [x] Global indent-style preference — Settings → Editor → "Indent style" + **Editor: Set Indent Style…**
      palette command: force Spaces or Tabs for Tab/Enter, or keep Detect (per-file auto-detection).
      A file's `.editorconfig` `indent_style` wins; the global pref is the fallback above per-file detect
- [x] EditorConfig (`.editorconfig`) — resolves the nearest config chain (nearest-dir-wins, up to `root`)
      and applies indent style/size + `tab_width`, `end_of_line`, `charset` (utf-8/utf-8-bom/latin1/
      utf-16le/be, round-tripped on read & save), `max_line_length` (column ruler), and on-save
      `trim_trailing_whitespace` / `insert_final_newline`. Glob sections (`*` `**` `?` `[seq]` `{a,b}`
      `{n1..n2}`). On by default; Settings → Editor + **View: Toggle EditorConfig**. Local files only
- [x] AI inline completion — ghost-text continuations at the caret after a ~600 ms pause (Tab accepts),
      riding the existing prose-ghost presentation; windowed prefix/suffix prompt, stop-at-newline,
      128-token cap, generation-guarded (typing supersedes the in-flight request); its own fast model
      (default `claude-haiku-4-5`). Off by default under Settings → AI Actions. *(Next: multi-line
      ghost rendering, accept-word-by-word, per-language enable list.)*
- [x] AI connection status — a live green/red health check on Settings → AI Actions (and palette
      AI: Test Connection): a tiny one-token ping to the configured provider/endpoint/key/model,
      re-checked on page-open and debounced on edits. Surfaces a wrong endpoint / bad key / unknown
      model immediately. Mirrors the Git/Mermaid/LSP found-not-found status idiom.
- [x] AI explanation attribution — a localized footer records the provider agent and response model,
      including the model selected by a local server when no model is configured.
- [x] LM Studio / Bionic integration — dedicated AI actions provider, isolated local configuration,
      and an OpenCode ACP agent preset using the same endpoint/model/token. All six locales include
      setup guidance; local tokens remain separate from Anthropic and other OpenAI-compatible keys.
- [x] Local LLM support (LM Studio / Ollama / vLLM) — an OpenAI-compatible provider for every AI feature
      (actions + inline completion): AiProvider enum + OpenAiSse reader (data-only SSE, `[DONE]`,
      `choices[].delta.content`, `finish_reason`→Anthropic stops), provider-aware AiClient headers/body,
      Settings.aiProvider/aiEndpoint (default LM Studio localhost, no key). Palette AI: Set Provider /
      Set Endpoint. *(Next: base/FIM completion models, per-request timeout tuning, model-list picker.)*
- [x] Codex for AI Actions — reuse the Codex login through its ACP adapter for explain, rewrite and
      commit messages, with separate text-only sessions and setup guidance.
- [x] AI actions (direct Anthropic API) — streamed one-shot features over `java.net.http` (no SDK, no new
      dependency): commit-message generation from the staged diff (into the Commit window), explain
      selection (into a Markdown buffer), rewrite selection per instruction (one undoable edit, aborts if
      the buffer changed). Off by default (Settings → AI Actions); model + API-key settings with palette
      parity. *(Next: inline ghost-text completion (Tier 4), diff-preview for rewrites, keychain key
      storage, token/cost readout.)*
- [x] Embedded AI agent (ACP) — an Agent Client Protocol client (newline-delimited JSON-RPC over stdio)
      driving a user-installed agent (default: Claude Code via `claude-agent-acp`) in an **AI Agent** chat
      tool window; fs reads serve open buffers' live text, fs writes apply as undoable buffer edits,
      permission requests pop a dialog. Off by default (Settings → AI Agent). No new dependency.
      *(Next: rich transcript (markdown/tool-call cards), diff-preview for edits, session persistence,
      agent-side MCP server pass-through, multiple sessions.)*
- [x] MCP server — a minimal Model Context Protocol server (loopback HTTP + bearer-token auth) embedded in
      the editor, exposing live state + the command registry to an LLM agent (twelve tools, incl. undoable
      buffer edits + save + open/navigate + symbols + git status); off by default
      behind a security notice (Settings → MCP Server). No new dependency
- [x] Local file history — IntelliJ-style snapshots of local files on save / auto-save / before an
      external reload, independent of any VCS; a **File History** tool window (`M-g l`) lists revisions
      (date/time, reason, size; latest tagged *Current*), double-click for a read-only diff vs current,
      restore = undoable whole-file replace. Gzip'd content-addressed blobs under `<configDir>/history/`,
      deduped, configurable retention. On by default; local-only; off in Simple UI
- [x] Emacs fill commands — Fill Paragraph (`M-q`), Fill Region, Set Fill Column (`C-x f`): re-wrap to a
      fill column, preserving indentation + an adaptive fill prefix (line comments, `>` quotes, Javadoc `*`)
- [x] LSP Format Document — whole-file reformat via the language server (palette + editor right-click),
      undoable, when the server advertises formatting
- [x] File-type icons — per-type glyphs everywhere a file is listed (tabs, Project tree, pickers, Switcher,
      finders); plus a "Current Folder" Project explorer when no project is open
- [x] Plugin support + a signed plugin registry — extend Editora via a Java SPI or a declarative
      `plugin.json` (commands, keybindings, tool windows, editor menu items, status-bar segments;
      snippets/templates). Off by default, full-trust, loaded via a child `URLClassLoader` so the same jar
      works in dev and the packaged installers. **Browse & install** from a curated GitHub registry or a
      local `.zip`; **19 plugins published** (text/encode/hash/json-xml/slug/box, UUID-timestamp inserters,
      markdown-TOC, formatter, open-on-GitHub, reveal/terminal, scratchpad, regex-tester, color-picker,
      word-count, calculator, task-runner, lorem-ipsum). **Security:** the index is verified against a
      bundled Ed25519 signature (*Require signed plugins*, default on), downloads are SHA-256-verified over
      HTTPS with bounded reads, and a capability-disclosure confirm is shown before enabling. See
      `docs/plugins.md`
- [x] Git history, blame & stash (IntelliJ/VSCode parity) — a **Git Log** tool window (`M-g h` / *Show File
      History*): browse commits, see a commit's files, double-click for a read-only diff, right-click to
      Copy Hash / Checkout / Reset / Revert / Cherry-Pick / New Branch. **Blame** (`M-g a`: a gutter
      column with each line's author and commit date, shaded by age; off by default). **Stash**
      push/pop/apply/drop (palette + VCS menu; the branch dropdown offers stash and unstash). All
      Git-gated (off in Simple UI mode)
- [x] Simple UI mode — a one-toggle minimal layout (toolbar icon, **View: Toggle Simple UI Mode**,
      Settings → Application, or `--simple`): hides the extra toolbar groups (new-from-template, recent,
      find-in-files, split, project selector), the tool-window stripe, breadcrumb, the entire gutter
      (collapsed regions unfolded first), minimap, and most status-bar segments — keeping tabs, the core
      toolbar icons (incl. **Open**), and echo/read-only/zoom/Ln-Col/file-size. Also disables the heavier features
      (LSP, debugging, HTTP client, Git, multiple cursors / column selection). Persisted; `--simple` is a
      session-only override; saved preferences are untouched and restored on exit
- [x] Remote file access (SFTP) — connect over SSH/SFTP and edit a server's files as if local: the remote
      folder mounts in the Project tool window, open/edit/save go straight over SFTP, saved connections
      (metadata only) reconnect via a picker, a Remote Sites tool window (M-g r), a Settings → Remote
      management page, or a Welcome-page quick-connect list; local-process features (LSP/DAP/Git/Run/HTTP)
      auto-disable for remote files. Off by default; built on Apache MINA SSHD (Remote: Connect / Saved
      Connections / Manage Remote Sites / Open File / Disconnect)
- [x] HTTP Client (`.http`/`.rest` files) — a green ▶ on every request runs it with the built-in JDK
      HTTP client; response (status/headers/pretty-JSON/timing) in an HTTP Client tool window (`M-0`) with a
      highlighted viewer, history, Copy/Import as cURL. Near IntelliJ parity: `{{var}}`/`@var` + dynamic vars
      (`$random`/`$datetime` with date math/`$dotenv`), request chaining, multipart + external-file bodies,
      environment files (`http-client.env.json` + `$shared`), Basic/Digest auth, auto URL-encoding,
      response-to-file, per-request directives, run-whole-file
- [x] HTTP Client — JavaScript response handlers (`> {% %}`, `> ./check.js`) on the user's Node.js (trust gate,
      minimal environment, permission model, timeout), a Tests block, `# @assert` / `# @capture`, and session
      variables (`client.global`, `@capture`) as `{{name}}`; test results kept in History (phase 1)
- [x] HTTP Client — JavaScript phase 2: pre-request scripts (`< {% %}`, `< ./pre.js`) with `request.variables.set`
      (script values never resolved; a script-chosen host is a dynamic host for the secrets prompt), the JetBrains
      `crypto` API and `jwt`, `client.global.headers`; an unrun pre-request script keeps its request unsent
- [x] HTTP Client — JavaScript phase 3: Debug Request (`--inspect-brk` + `--allow-inspector`, js-debug `attach`);
      breakpoints on a `.http` file's script lines and in script files (no source maps: the shim names the `.http`
      file and its line offset)
- [ ] HTTP Client — scripts: `crypto.subtle`, `xpath`, streamed responses, Debug All (a Run All under the debugger)
- [ ] HTTP Client — JetBrains gaps left by the 2026-10 review (the review's 55 findings are fixed):
      WebSocket / GraphQL / SSE streaming, OAuth 2.0 (`{{$auth.token}}`), TLS options (`SSLConfiguration`: skip
      verification, client certificates) and a proxy setting, a persistent cookie jar, compare with a previous
      response, Postman / OpenAPI import, and a headless `--http-run` for CI
- [x] HTML Live Preview — a floating browser icon on `.html`/`.htm`/`.xhtml` files opens them in a detected
      browser (Safari/Chrome/Firefox/Edge/system default) served over a loopback JDK `HttpServer`, with
      live-as-you-type reload (assets load from disk; the page from the live buffer text); off by default
      (Settings → HTML Preview); `htmlPreview.open` / `htmlPreview.openIn` / `view.toggleHtmlPreview`
- [x] File templates — "New File From Template" (`C-c C-n`): single- or multi-file templates with a
      `${var}` wizard and `$0`/`${cursor}` placeholders; bundled (Java class, HTML page/bundle, Markdown,
      Python) + user templates in `~/.editora/templates/`
- [x] Debugging (DAP) — full debugger for **Java** (java-debug over jdtls), **Python** (debugpy), and
      **JavaScript/Node** (vscode-js-debug): breakpoints (conditional/logpoints), step/resume/pause/
      run-to-cursor/jump-to-line, call stack + variables + watches + set-value, inline values + hover, an
      IntelliJ-style Debug tool window (`M-g d`); off by default
- [x] Diff viewer & merge — loss-aware side-by-side / unified review (vs HEAD, a commit, another file,
      clipboard or empty text, two directory trees, staged or working repository changes, or a multi-file
      patch) with side swapping that preserves the editable local target,
      word/context/whitespace controls, case-insensitive matching, bounded smart/positional line alignment,
      guarded live refresh, line/hunk/all/EOF apply,
      a live-recomputed editable Result draft with atomic guarded apply,
      Git stage/unstage/revert, large/binary fallbacks, patch export, and ancestor-aware three-way conflict
      resolution with automatic compatible-edit merging and an editable Result pane
- [x] Multiple cursors & column/box selection — VS Code–style multi-caret editing (add caret at next
      occurrence / above / below) + Alt-drag column selection, via the personal RichTextFX fork
- [x] LSP support — **21 language servers** auto-detected on PATH (per-server Settings command + enable,
      off by default): Java (JDT LS), TypeScript/JavaScript, Python (Pyright), XML (lemminx), JSON,
      Bash/Shell, YAML, Go (gopls), Rust (rust-analyzer), PHP (phpactor), Ruby (ruby-lsp), C/C++ (clangd),
      C# (csharp-ls), HTML, CSS, Kotlin, Lua, Dockerfile, SQL (sqls), Terraform (terraform-ls), TOML (taplo) —
      diagnostics + Problems window (`M-8`) + minimap/scrollbar stripes, go-to-definition (`M-.`),
      find references (`M-?`), hover (`C-c h`), LSP completion, and TS/PHP auto-imports
- [x] Markdown editing — IntelliJ-style floating format bar on selection (bold/italic/strikethrough/code/
      link/list + Normal–H1…H6), `C-c`-prefixed shortcuts + right-click Format menu; smart list/blockquote
      continuation on Enter, heading promote/demote, link helpers (Ctrl/Cmd-click to open), GFM table reflow
      + cell navigation (Tab/Shift-Tab, Enter adds a row), image paste/drag-drop, and smart link paste
- [x] Run a file from a gutter ▶ — Java 25 compact source (`java <file>`), Python (`python3`), and shell
      (the interpreter its shebang names, else `bash`); streams output into a Run tool window (`M-9`)
- [x] Print — native printing of code or the Markdown preview with a print-preview window (always light),
      reusing the PDF layout core (Settings → Editor → Export & Print); `editor.print` / `preview.print`
- [x] Export to PDF — code (searchable, embedded font, syntax highlighting + optional line numbers,
      always light theme), Markdown (native vector text), and standalone Mermaid `.mmd` (via mmdc);
      `editor.exportPdf` / `preview.exportPdf`; Settings → Editor (line numbers / highlighting / page size)
- [x] Mermaid diagrams — `.mmd` files + ` ```mermaid ` blocks in the preview (mmdc), export to SVG/PNG/PDF,
      live `maid` linting (squiggles), keyword + snippet autocomplete (Settings → Mermaid, off by default)
- [x] Welcome page — VSCode-style editor-area empty state (New File / Open File / recent) shown when no
      files are open, replacing the empty Untitled buffer; `--new-file[=name]` bypass; reworked after the 2026-10-17 UI review
      (Recent Projects, numbered entries, Customize keymap/theme, zoom-scaled layout, editor-area hint once
      the last tab closes)
- [x] UI localization (i18n) — interface translated to English, Italian, Spanish, French, Portuguese,
      German; language picker in Settings → Appearance (applies on restart); key-parity test
- [x] Settings window redesign — sidebar categories, search, live preview, Reset to Defaults; Tool
      Windows + About moved out
- [x] Git support — native CLI: status-bar branch + ahead/behind, gutter change bars vs HEAD, Git tool
      window (stage/unstage/discard/commit), and fetch/pull/push + branch switch/create commands
- [x] Personal Notes — file-attached annotations (word/line/range/file scope, body/tags/status),
      content-hash + path identity (survive rename/move), gutter + highlight + hover indicators,
      tool window (`M-5`), `M-g n` jump, JSON export, per-project `notes.json`
- [x] Bookmarks — per-project, gutter markers + notes, tool window (filter, reorder via Alt+Up/Down /
      menu / drag-and-drop), `M-g b` cross-file jump picker, stored in `bookmarks.json`
- [x] Markdown preview — IntelliJ-style Editor / Split / Preview, live + off-thread, Ctrl+wheel zoom
- [x] Read-only / View mode (`C-x C-q`) — with "View Mode" banner and Space/Backspace paging
- [x] Projects — single-folder workspaces, per-project session + bookmarks
- [x] Switcher — open-files popup in tab order
- [x] Tool windows (Project, Structure, Bookmarks, File Information) + focused-window highlight
- [x] Zen mode + floating "Z" exit button
- [x] Navigation key hints in the Command Palette, Jump-to pickers, and file finder
- [x] Recent files, editor themes, text zoom
- [x] Snippets — VS Code/TextMate syntax, bundled for all 21 languages + user overrides
- [x] `--dev` mode (isolated `~/.editora-dev`), `--config-dir` / `EDITORA_CONFIG_DIR`, CLI file/project/zen args

## Editing
- [x] Smart backspace — clear the indent in one press / jump back on a blank auto-indented line
- [x] Auto indent
- [x] Smart indentation
- [x] Language indentation aware for the 21 languages we support
- [x] Autoclose `()[]{}` and quotes
- [x] Highlight matching braces
- [x] Comment/uncomment code region
- [x] Fill paragraph/region (Emacs `M-q` / Fill Region / `C-x f` set fill column) — re-wrap to a fill
      column, preserving indentation + an adaptive fill prefix (line comments, `>` quotes, Javadoc `*`)
- [x] Smart line start (`C-a`) — first press to the first non-whitespace, second toggles to column 0
- [x] Markdown formatting — format bar + smart list/heading/link/table editing (see "Recently shipped")
- [x] Format document — **LSP: Format Document** reformats the whole file via the language server
      (`textDocument/formatting`, when it advertises formatting), undoable; palette + editor right-click.
      (GFM table reflow also exists.)
- [x] Column select support — column/block selection (overlay + column-aware edits)
- [x] Emacs registers — `C-x r s` (copy; `C-u` cuts), `C-x r i` (insert, caret before), `C-x r SPC` (point),
      `C-x r j` (jump, opens the file), `edit.viewRegisters` picker. Pure `editops/Registers` per window;
      positions shift with edits (`MarkRing.shiftOne`) while their file is open; the one-key reader is
      `ui/ReadCharSession`, shared with zap-to-char. *Deferred: number registers (`C-x r n` / `C-x r +`),
      rectangle and window-configuration registers, persisting registers across restarts*
- [x] Rulers and indent guides — `Settings.rulers` + `languageRulers` (schema 123; `editor/RulerColumns`
      resolves language list → global, `.editorconfig max_line_length` replaces the first / `off` hides);
      `ColumnRuler` is now one line per column from a single column-0 measure. `editor/IndentGuideOverlay`
      (Canvas, lazy, on by default; hidden in Zen/Simple/large files): column 0 from one char-bounds query, a
      paragraph-bounds query per visible indented line, blank lines from `editops/IndentLevels`, and a
      frame key that skips repaints when nothing it draws changed (~13% of keystrokes repaint while typing).
      *Deferred: highlighting the caret's own block guide; a structured per-language rulers editor*
- [x] Line commands — `edit.insertLineBelow/Above`, `edit.deleteLine` (no kill ring), `edit.selectLine`
      (grows by lines), `edit.indentLines/outdentLines` (caret anywhere). Pure `editops/LineCommands` per caret,
      run at every caret through `MultiCarets.applyAtEachCaret` (Tab's `MultiTab.plan` fan-out), one undo step;
      folds at the carets opened first; Markdown ordered lists renumbered.
      *Deferred: Duplicate / Move Line at every caret (still the primary caret only)*
- [x] Multiple cursors support — VS Code–style multi-caret (add at next occurrence / above / below) +
      Alt-drag column selection (personal RichTextFX fork); see "Recently shipped"
- [x] Multi-caret extras — `edit.splitSelectionIntoLines` (Sublime: each line's selected part),
      `edit.addCaretsToLineEnds` (VS Code Shift+Alt+I), `edit.skipOccurrence` (Ctrl+K Ctrl+D: the newest
      selection moves on, wraps) and `edit.undoLastCaret` (Ctrl+U: the extra caret added last). Pure planning in
      `editops/CaretPlans`; creation order from `MultiCarets.extras()`; no fork change.
      *Deferred: VS Code's full cursor-state undo (Ctrl+U restores any earlier caret set, not only removes the
      newest), case-insensitive / whole-word occurrence matching*
- [x] Advanced Undo/Redo support — word/line-level undo coalescing (boundary + idle breaks) **and** an
      Undo History tool window (`M-g u`: in-session checkpoints, jump-to-restore). *The undo tree (branch
      recovery) was deliberately not pursued — it would mean replacing RichTextFX's linear undo engine for a
      niche payoff; revisit if there's demand.*
- [x] Spell check support — Lucene Hunspell, red squiggles, suggestions, user dictionary, en_US/en_GB; bundled technical-terms dictionary (toggle in Settings)
- [x] Private comments/notes — see **Personal Notes** under "Recently shipped"
- [ ] Line commands at carets whose lines meet (`MultiCaretLineCommandOverlapTest`, disabled): Delete Line with a
      caret on each of the last two lines leaves the last one, and Delete / Indent Lines with two selections sharing
      a line skip the lines only the second one touches. `MultiTab.plan` drops an edit that overlaps an earlier one;
      line commands need the carets whose lines meet joined into one edit.

## Search
- [x] Incremental Search — find bar searches as you type (debounced), jumps to the nearest match
- [x] Regex search — regex + case-sensitive + whole-word toggles in the find bar
- [x] Multi-file search — Find in Files (`C-S-f`): project + open buffers, off-thread, with replace-in-files
- [x] Search results panel — Search Results tool window (`M-6`), grouped by file, Enter/double-click to jump
- [x] Find in Files extras — include/exclude globs, query history (editable combo), regex `$1` replace, ripgrep badge, bold file names, right-side default
- [x] Highlight all matches — every match highlighted live in the editor (current one accented)
- [x] AceJump support — `M-g j`: type a char, then a label, to jump the caret to any on-screen occurrence

## Code intelligence
- [x] Autocomplete support — code: snippet popup (Enter/Tab); prose: inline ghost text (Tab); auto +
      `C-M-i`/`M-/` trigger; Settings toggle. (Next: document-words, LSP, fuzzy matching.)
- [x] LSP support — **21 servers** (see "Recently shipped"): diagnostics + Problems window (`M-8`) +
      minimap/scrollbar stripes, go-to-definition (`M-.`), find references (`M-?`), hover (`C-c h`),
      LSP-backed completion, TS/PHP auto-imports, and **Format Document** (whole-file reformat).
      Server-centric registry, per-server Settings, off by default. Document symbols power the Structure
      tool window. (Next: format-on-save; rename, code actions, quick fixes.)
- [x] Fix structure for the 21 languages we support — the Structure tool window now builds from the
      language server's `textDocument/documentSymbol` (precise hierarchy, real kinds, per-kind icons,
      method signatures), with the fold-region/TextMate heuristic as the fallback for non-LSP files;
      sort (Position/Name/Kind) + kind filter, expanded by default
- [x] Multi language support — UI string translation (en/it/es/fr/pt/de); see "UI localization (i18n)"
      under "Recently shipped"
- [ ] One "go to symbol": `lsp.gotoSymbol` and `index.gotoSymbol` are separate commands; make one that asks
      the language server and falls back to the symbol index. See
      [code navigation](docs/subsystems/navigation.md).
- [ ] Code lenses above a line: LSP code lenses (`Settings.codeLens`) render at the end of the line; a lens
      above it needs a vertical editor decoration the RichTextFX fork does not have yet (`Inlay` is
      horizontal); scope that rendering capability first. See
      [code navigation](docs/subsystems/navigation.md#two-things-deliberately-absent).

## Snippets
- [x] GUI for Snippet management — Settings → Snippets: a master-detail editor (language picker +
      per-language user-snippet list + name/trigger/description/body form), saving to
      `<configDir>/snippets/<lang>.json`. Palette `Snippets: Manage Snippets…` (`snippets.manage`)

## Files & version control
- [x] Git support — native CLI (branch/status, gutter change bars, commit workflow, fetch/pull/push)
- [x] Diff viewer + merge-conflict UI — side-by-side / unified diff (vs HEAD / commit / another file),
      lazy recursive directory comparison, multi-file staged and working-tree review, word-level highlights,
      apply-hunk / apply-all, patch export, Git-stage Base/Ours/Theirs merge and an
      editable Result pane
- [x] Local file history — IntelliJ-style snapshots on save / auto-save / before an external reload; a
      **File History** tool window (`M-g l`) lists revisions (date/time, reason, size; latest tagged
      *Current*), double-click for a read-only diff vs current, restore = undoable whole-file replace.
      Gzip'd content-addressed blobs + a per-project index under `<configDir>/history/`, deduped, with
      configurable retention (revisions/file, age, size/project). On by default; local-only; off in Simple UI
- [x] Detect external file changes — prompt to reload when a file changes on disk (focus-regain / tab switch)
- [x] Save All / Revert File / Reopen Closed Tab — `file.saveAll` (every editor group, untitled skipped, one
      summary status), `file.revert` (confirm only when dirty; reuses `reloadFromDisk`), `buffer.reopenClosed`
      (per-window `ClosedTabs` stack of 20, recorded only on user closes, caret restored). File menu: export
      formats moved into an inline Export submenu (`MenuBarModel.submenu`) — the menu is at the height
      `MenuPopupBoundsFxTest` allows. *Deferred: reopening diff/preview tabs, persisting the stack across
      restarts, Save All for diff Result panes*
- [x] Choose a file's encoding — `Buffer: Reopen with Encoding…` (strict re-read, first unreadable line/column
      named, nothing changed on failure) and `Buffer: Save with Encoding…` (a pending change until saved;
      outranks `.editorconfig`; refuses text the encoding cannot hold), both from a click on the status-bar
      encoding. ~45 common encodings by script plus every charset of the runtime (`jdk.charsets` is linked).
      The choice is remembered per file (`WorkspaceState.fileEncodings`, schema 16) and survives a crash copy.
      *Deferred: BOM-less UTF-16 as a choice (only via `.editorconfig`), auto-detection of CJK/Cyrillic
      encodings (a guess, not a choice)*
- [x] Auto-reload modified files
- [x] Remote file editing support — SSH/SFTP: browse/open/edit/save remote files; saved connections
      (metadata only); local-process features auto-disable for remote (see "Recently shipped")
- [x] Log mode support

## Keybindings
- [x] Complete emacs movement/text manipulation keybindings — backward-kill-word (`M-DEL`),
      upcase/downcase/capitalize-word + region (`M-u`/`M-l`/`M-c`, `C-x C-u`/`C-x C-l`), join-line (`M-^`),
      delete-horizontal-space (`M-\`), just-one-space (`M-SPC`), delete-blank-lines (`C-x C-o`),
      open-line (`C-o`), kill-whole-line (`C-S-DEL`), zap-to-char (`M-z`), forward/backward-sexp +
      mark/kill-sexp (`C-M-f`/`C-M-b`/`C-M-SPC`/`C-M-k`), beginning/end-of-defun (`C-M-a`/`C-M-e`),
      mark-paragraph (`M-h`), mark-whole-buffer (`C-x h`), move-to-window-line (`M-r`).
- [x] Abbreviations — simple text-replacement dictionary (a lighter abbrev-mode): `edit.expandAbbrev`
      (`C-x a e`), auto-expand-on-terminator (`view.toggleAbbrevMode`), `edit.defineAbbrev` (`C-x a g`), and a
      Settings → Editor → Abbreviations master-detail UI. Pure `editops/Abbrev` with Emacs-style case
      adaptation. *Flat global dictionary, not mode-local abbrev tables; not comment/string-aware.*
- [x] Auto-fill mode — break prose lines at the fill column as you type (Emacs `auto-fill-mode`). Pure
      `editops/AutoFill`; a guarded `plainTextChanges` handler on `EditorBuffer`. *Prose-only (plaintext +
      Markdown); single-char self-insert only (not paste/reload); not comment-aware in code (deferred with
      the prose gate).*
- [x] `C-u` prefix (universal) argument — `C-u`/`C-u C-u`/`C-u <digits>`/`C-u -`, repeats the next command
      (or count-aware commands read it: `C-u C-SPC` = pop-mark), and self-inserts a character N times. Pure
      `command/PrefixArg` state machine + `KeyDispatcher` wiring; bound only in the Emacs keymap.
      *Repeat-based, so a negative argument doesn't reverse motion and `C-u 0`-style specials aren't honored;
      native unbound keys (arrows/Backspace) aren't repeated — use the bound C-n/C-f/… equivalents.*
- [x] Occur — `M-s o`: regexp-match the current buffer's lines in a picker, jump to a match (buffer-scoped
      counterpart to Find in Files). *Picker, not a persistent occur-buffer with occur-edit.*
- [x] Tabify / Untabify — `edit.tabify`/`edit.untabify`, pure `editops/TabConvert`, region or whole buffer.
- [x] Align regexp — `edit.alignRegexp`, pure `editops/AlignRegexp`; pads to align a pattern's column.
      *Adds spaces only (no whitespace collapse / capture-group alignment); character columns.*
- [x] Mark ring — `C-SPC` pushes the caret onto a per-buffer ring (bounded 16, edit-tracked), `C-x C-SPC`
      (`edit.popMark`) pops back and cycles. Pure `editops/MarkRing`. *Explicit marks only — automatic
      jump-back is the separate NavigationHistory; no C-u prefix, so pop is its own command; session-only;
      no global (cross-buffer) mark ring.*
- [x] Query-replace — interactive `M-%` / `C-M-%` (regexp): per-match `y`/`n`/`!`/`.`/`q` loop, regex
      group expansion, case-insensitive search. Pure `editor/QueryReplace` kernel + a modal session.
      *`,` (replace-and-pause), `^` (back to previous), region-restricted replace, and case preservation
      are deferred; the Emacs keymap's `M-%` was repurposed from the find bar's replace.*
- [x] Narrowing — `C-x n n`/`C-x n d`/`C-x n f`/`C-x n w`. True narrowing (the document text really is
      swapped), made safe by `EditorBuffer.getContent()` meaning the whole document so save/autosave/diff/
      history/find-in-files stay correct unchanged. *LSP suspended while narrowed; marker persistence
      suspended; undo history dropped at the boundary; narrowing is session-only and does not nest.*
- [x] Rectangles — the `C-x r` family: kill/copy/yank/delete/clear/open, string-rectangle and
      rectangle-number-lines, over the mark-based selection, each a single undo step and remembered
      separately from the kill ring. *Character columns, so tab-indented text does not line up with the
      display; rectangle registers deferred with registers generally.*
- [x] Kill ring — every kill command feeds a bounded ring; `C-y` yank, `M-y` yank-pop, consecutive-kill
      accumulation (forward appends, backward prepends), a palette picker over past kills, and system-clipboard
      bridging in both directions. *Per window and session-only; registers / rectangles / `C-u` prefix argument
      remain deferred.*
- [x] Fully configurable shortcuts — keybinding editor in Settings → Keymaps: searchable command list,
      multi-key chord recorder, conflict warnings, per-command + global reset; live (no restart), persisted
      as overrides on top of the active keymap theme
- [x] Keybinding themes — switchable in Settings → Keymaps / `keymap.select`, live (no restart), per-OS
      (Ctrl vs Cmd): **Emacs** (default), **CUA**, **Sublime Text**, **VSCode**, **IntelliJ IDEA**
- [x] Vim mode — modal editing over any keymap (`com.editora.vim`, `ui/VimSupport`): modes, operators × motions ×
      text objects, counts, registers, `.`, `q`/`@`, marks, search, the `:` command line; checked against Neovim
      (docs/subsystems/vim.md). Then a vimrc with mappings and a leader key, surround, `Ctrl-W`, marks that follow edits,
      `:registers`/`:marks`. Then Vim in text fields (modes in text areas, command-line keys in one-line fields); marked alpha. Then
      Vim's motions in tool-window lists and trees.
      Then normal mode at several carets.
      Then `:s///c`.
      Then `=`, through the new Edit: Reindent Lines.
      Then `cmap`, with a caret on the command line.
      Then `<expr>` mappings, with an expression evaluator. Then sneak and easymotion (`:set sneak`, `:set easymotion`,
      and Go: AceJump Word).
      *Next: what the 2026-11-29 review deferred: `.` after insert and visual mode, `:s` across lines, `\zs` and `\V`,
      register `"1` rules, counts at several carets.*
- [x] Standard accelerator commands — `edit.selectAll` / `edit.duplicateLine` / `edit.moveLineUp` /
      `edit.moveLineDown`, bound in the CUA/Sublime/VSCode/IntelliJ keymaps

## UI / UX
- [ ] UI final touches (fonts, colors, etc.)
- [x] Pretty up Settings Window — sidebar categories, search, live preview, reset
- [x] File-type icons — a per-type glyph (language logos, image/archive/PDF/table/…, generic fallback)
      everywhere a file is listed: tabs, Project tree, Open-Files/Recent pickers, Switcher, file/folder finders
- [x] "Current Folder" explorer — with no project open, the Project tool window roots at the active file's
      folder and follows the focused tab
- [x] Upgrade breadcrumbs support — _partial:_ Reveal in File Manager / Open Terminal Here on a crumb
- [x] Fix Zen mode
- [~] Font ligatures (Fira Code / JetBrains Mono `=>`, `!=`, …) — **not feasible on the current stack.**
      Programming ligatures are OpenType contextual alternates (`calt`), and JavaFX exposes no
      feature-control API (no `-fx-font-feature-settings`, no `Font` method) — it only auto-shapes
      complex scripts, never Latin programming ligatures. Even if it did, RichTextFX's editing model
      maps one char → one glyph cell for caret/selection/hit-testing, which ligature glyph-substitution
      breaks (the caret lands in the wrong column). Would require both JavaFX feature support *and*
      ligature-aware caret math in the fork. Deferred unless JavaFX adds OpenType feature control

## Extensibility & integration
- [x] Plugins/API support — Java SPI (`com.editora.plugin.Plugin`) + declarative `plugin.json`
  (keymap / external commands / snippet & template dirs); contributes commands, keybindings, tool windows,
  editor right-click items, and status-bar segments. The `ActiveEditor` facade does
  `filePath`/`text`/`selectedText`/`caretLine`/`replaceSelection`/`insertAtCaret`/`setText`/`openPath`, and
  `PluginContext` adds `openUrl`/`log`/`setStatus` + path accessors. Off by default (Settings → Plugins).
  Loaded via a child `URLClassLoader` so it works in the sealed jlink installers. **Registry + install:**
  browse a curated GitHub-hosted `index.json`, install (download + SHA-256 verify + zip-slip-guarded unzip)
  or install from a local `.zip`; per-plugin Remove. **19 plugins published** in the
  [adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins) registry (which also
  carries each plugin's source), with 18 worked examples under `examples/`. **Security:** the index is
  verified against a bundled **Ed25519 signature** (`Settings.pluginRequireSignature`, default on, blocks an
  unsigned/unverified registry; sign with `scripts/PluginSigningTool.java`); a **capability-disclosure
  confirm** (jar? external commands? keybinding remaps?) runs before enabling at every arming point; reads
  are size-bounded and a non-default registry host is flagged. See `docs/plugins.md`.
  *Deferred: sandboxing, hot reload, gutter-marker contributions, GitHub-API/per-repo discovery,
  per-plugin/TOFU signing, auto-update.*
- [x] External Tools support
- [x] MCP support — a minimal **Model Context Protocol** server embedded in the editor (loopback HTTP +
      bearer-token auth) so an LLM agent (Claude Code, …) can observe state, edit files, and drive the
      command registry. Twelve tools — reads `list_open_files` / `read_buffer` / `get_selection` /
      `get_diagnostics` / `document_symbols` / `git_status` / `find_in_files` / `list_commands`, writes
      `edit_buffer` (undoable str-replace / whole-buffer edits) / `save_buffer`, actions `open_file`
      (with line:col navigation) / `execute_command`; writes `<configDir>/mcp-endpoint.json` for discovery;
      status-bar indicator (click to copy the connection command). Off by default behind a security-notice
      dialog (Settings → MCP Server; `view.toggleMcp` / `mcp.copyEndpoint`). No new dependency
      (`jdk.httpserver`). (Next: resources/prompts, stdio transport, TODO-scan + open-tabs tools.)

## Packaging
- [ ] Sign native installers

## Settings sync follow-up

- [x] Sync snippets, abbreviations, templates and the personal dictionary through a Git repository;
      see [settings sync](docs/subsystems/settings-sync.md).
- [x] Sync the named keyboard macros (off by default).
- [ ] Sync preferences, keymaps and themes (needs a machine-local key list and API-key stripping).
- [ ] A per-entry conflict picker, and restoring an entry from the repository history.
- [ ] Sync on quit, bounded so a slow remote cannot hold the exit.
- [ ] Import a configuration zip.
