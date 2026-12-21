# Refactoring and structure tools for agents (plan, 2026-12-16)

Status: R1–R7 built in PR #2477; R8 (the benchmark) built, with its first numbers for Claude Code in
[Results (R8)](#results-r8); the Editora Agent's half waits for a run with a provider's key. adl took all six
decisions (D1–D6) as recommended on 2026-12-16 ([Decisions](#decisions)).

## Why now

On 2026-12-15 JetBrains announced its plan for agent-driven development
([Redefining the IDE](https://blog.jetbrains.com/blog/2026/12/15/redefining-the-ide-intelligence-delivered-everywhere/)).
Its central piece for agents is **IDE CLI**: the IntelliJ code engine packaged for agents, so that an agent can find
usages, resolve symbols across libraries, check diagnostics and **refactor safely** instead of grepping and editing
each use by hand. Netflix connected a headless build of that engine to Claude Code and Codex on its own Java and
Kotlin code. The agents used 20–30% fewer tokens and less time, and their answers were as correct or better.
JetBrains Focus, a free lightweight editor with agents and Git built in, follows in an EAP early in 2027.

Editora already gives agents part of this over MCP (`lsp_definition`, `lsp_references`, `lsp_hover`,
`workspace_symbols`, `document_symbols`, `get_diagnostics` and the debug tools). What it does not give them is the
half that changes code by its structure, and the structure queries a refactoring needs first: rename, call and type
hierarchy, implementations, code actions and formatting. The editor has all of these for the user. This plan brings
them to agents.

A headless mode (`editora mcp --project <dir>`, with no window open) is the other half of IDE CLI. It is out of
scope here ([Later](#later)).

## What exists today

Most of the work is wiring. The editor's own refactorings and the native Editora Agent already have the parts.

| Need | Already there | Reached by agents? |
|---|---|---|
| Rename | `LspRename.previewRename` (no apply), `RenamePreview.summarise` (rows, hazards), `LspCoordinator.applyWorkspaceEditsAsync` (transaction, journal, Undo Last Refactoring) | **The native Editora Agent only**: `harness/EditTools.renameSymbol` calls `McpBridge.renameSymbol`, which `WindowMcpBridge` (`ui/WindowMcpBridge.java:1851`) and `WindowlessMcpBridge` (`ui/WindowlessMcpBridge.java:987`) implement. `McpWindowRouter` does not forward it, and the MCP server does not list it. |
| Implementations, type definition | `LspNavigationRequests.implementation`, `typeDefinition`, `declaration` | No |
| Call hierarchy | `LspNavigationRequests.prepareCallHierarchy`, `callHierarchyChildren`; `HierarchyPanel` shows it | No |
| Type hierarchy | `prepareTypeHierarchy`, `typeHierarchyChildren` | No |
| Code actions | `LspCodeActions.codeActions` (preferred first, disabled dropped, `only` kinds), `applyCodeAction`; `LspManager.CodeActionItem` keeps the request-time documents for the stale check | No |
| Organize imports | `LspOrganizeImports.organizeImports` | No (it is a code action kind too) |
| Formatting | `LspManager.formatDocument`, `rangeFormatting`, `formatFailure` | No |
| Multi-file edit safety | `WorkspaceEditDrafts` (request-time text), `WorkspaceEditMapper.unchangedSince`, `WorkspaceEditHazards`, `WorkspaceEditJournal`, `WorkspaceEditStaging` | Through the rename path only |

The windowless bridge refuses a rename that moves, creates or deletes files ("it needs an IDE window") and writes
each file through its own writer, one Local History copy per file. The window bridge applies the whole edit as one
transaction.

## Rules every tool follows

1. **The same answer as the editor.** Each tool calls the method the editor's command uses, never a copy. When the
   user's command and the agent's tool would differ, the tool is wrong.
2. **Changes follow the edit rules of `edit_buffer`.** A tool that changes code is `Kind.EDIT` (or `WRITE` when it
   moves or deletes files) in `McpToolCatalog`. While every agent edit needs approval (`editsNeedApproval`, set by
   the chat mode since PR #2453), it waits for the user like `edit_buffer` does: `McpTools.waitsForUser`,
   `McpTasks.TOOLS` and `McpStdio`'s task list all name it. Otherwise it applies at once.
3. **Preview before apply.** Every changing tool takes `dry_run`. With it, the tool returns what would change (files,
   edit counts, file moves, and the hazards `WorkspaceEditHazards` finds) and changes nothing. Agents learn the scope
   of a change for the price of one call.
4. **One undo.** An applied change is one Undo Last Refactoring (window) or one Local History copy per file
   (windowless). The result says which.
5. **Bounded answers.** Lists are capped (the existing `MAX_HITS` style, with "…(N more)"), hierarchies have a depth
   limit, and every LSP wait uses `LSP_WAIT_SECONDS`. An agent never gets an unbounded tree.
6. **Places are 1-based `path`, `line`, `column`,** as the existing `lsp_*` tools take them. A library place keeps
   its `jdt://` URI.
7. **Every client gets them.** External MCP clients, ADE chats, Claude Code through the plugin, and the native
   Editora Agent (`harness/`) get the same tools. The native agent's tool and the MCP tool share the bridge method.
8. **Nothing on a hot path.** All tools are on demand. No listener, watcher or timer is added. Each PR says "no hot
   path touched" ([per-change check](performance.md#per-change-check)).

## The items

Sizes as in the other plans: S up to 2 days, M up to a week, L more.

### R1. `rename_symbol` over MCP · S

- **Arguments:** `path`, `line`, `column`, `new_name`, `dry_run`.
- **Behaviour:** the bridge's `renameSymbol`, now listed by the MCP server and forwarded by `McpWindowRouter`. The
  bridge gains a preview half (`previewRename` + `RenamePreview.summarise`) that `dry_run` and the approval card
  both use.
- **Approval:** when edits need approval, the user sees the rename's rows (file, edit count, moves, hazards in red)
  with Accept and Reject ([D2](#decisions)). A rename that moves files is `WRITE`, so it asks even in a mode that
  lets text edits through ([D3](#decisions)).
- **Windowless:** as today, a rename that moves files is refused with the reason. A dry run still answers.
- **Result:** "Renamed to X: N edits in M files. Undo Last Refactoring reverts it." and the files' new diagnostics,
  as `edit_file` appends them in the harness (`EditTools.diagnosticsAfter`).

### R2. `lsp_implementations` and `lsp_type_definition` · S

- Same arguments and result shape as `lsp_definition` (`{path, line, column}` list).
- `lsp_implementations` answers "which classes implement this interface / override this method": the question an
  agent otherwise greps for and gets wrong with generics and anonymous classes.
- `lsp_type_definition` goes from a variable to its type's declaration.
- `declaration` is left out: in the servers Editora runs it mostly matters for C and C++, where it finds the
  header's declaration rather than the definition ([D4](#decisions)).

### R3. `call_hierarchy` · M

- **Arguments:** `path`, `line`, `column`, `direction` (`incoming` default, or `outgoing`), `depth` (1 to 3,
  default 1).
- **Result:** the anchor, then the callers (or callees) as an indented list: name, container, `path:line`, and for
  `incoming` the call sites' lines. At most 50 nodes in all; a level that would pass the cap says how many it left
  out.
- **Cost:** one LSP request per expanded node, as the Hierarchy tool window makes them. Depth 3 with the node cap
  bounds it to about 50 requests.

### R4. `type_hierarchy` · S

- **Arguments:** `path`, `line`, `column`, `direction` (`supertypes` or `subtypes`; default as the tool window
  chooses: subtypes for an interface, `HierarchyPanel.opensOnSubtypes`), `depth` (1 to 5, default 2).
- **Result:** as R3. JDK and library types keep their `jdt://` URI.

### R5. `code_actions` and `apply_code_action` · M

- **`code_actions`:** `path`, `line`, optional `column`, `end_line`, `end_column`, and `kinds` (`quickfix`,
  `refactor`, `source`, `source.organizeImports`, …). It returns each action's `id`, `title`, `kind`, whether it is
  preferred, and the diagnostic it fixes when it fixes one.
- **`apply_code_action`:** `id`, `dry_run`. It applies through `LspCodeActions.applyCodeAction` and follows rule 2.
- **Ids:** an id stands for a `CodeActionItem` kept for the calling MCP connection only, until any document it was
  computed from changes or 5 minutes pass. A stale id gets "The file changed since code_actions: ask again."
- **Left out:** the jdtls actions whose command is a client-side prompt (`java.action.*Prompt`: Generate
  Constructors, Delegate Methods, Move, Change Signature…). They need the user's choices in a dialog
  (`LspRefactorings.runGeneratePrompt`). `code_actions` does not list them ([D5](#decisions)).
- Organize imports is `apply_code_action` on a `source.organizeImports` action. It needs no tool of its own.

### R6. `format_buffer` · S

- **Arguments:** `path`, optional `start_line` and `end_line`, `dry_run`.
- **Behaviour:** `formatDocument` or `rangeFormatting` with the project's indentation, applied to the open buffer as
  one undoable edit (nothing saved, as `edit_buffer`). When the server cannot format, the reason
  (`formatFailure`).
- **Approval:** as `edit_buffer`'s whole-buffer replace: the proposal diff.

### R7. Telling agents and users · S (spread over the PRs)

- `McpToolCatalog`: the schemas, and the `Info` titles and kinds.
- `ClaudeCli.EDITORA_TOOLS_PROMPT`: one more line, "rename_symbol, code_actions and format_buffer to change code by
  its structure, rather than editing each use", and `call_hierarchy` / `lsp_implementations` in the navigation line.
  `McpToolPromptTest` keeps the names honest.
- `harness/SystemPrompt` and the harness tools: `code_actions`, `apply_code_action`, `format_buffer`,
  `call_hierarchy`, `type_hierarchy`, `lsp_implementations` for the native agent (it has `rename_symbol` already).
- User guide: `user-docs/guide/mcp.md` § Code intelligence gets the read tools, and § Editing and saving the
  changing ones. The ten translations follow in one re-sync PR, as the earlier ones did.
- `CHANGELOG.md`.

### R8. Measure what it saves · M

The Netflix number will be quoted everywhere. Editora should have its own.

- **Tasks:** ten real tasks on this repository, picked to need structure: find every implementation of an
  interface, rename a public method used in many files, find what calls a method across packages, fix an unused
  import warning, move a constant, and so on.
- **Runs:** Claude Code with Editora's MCP server and `agentPreferEditoraTools` on, against Claude Code with only
  its own tools. Each task three times each way.
- **Measures:** tokens in and out, wall time, tool calls, and whether `mvn compile` and the task's check pass.
- **Where:** an opt-in probe beside `EditoraAgentProbeTest` (paid, never in CI, an expected skip), with the table
  written to `docs/`.
- The result decides whether the website may claim a number ([D6](#decisions)).

## Order and PRs

adl prefers one PR per feature. The tools are one feature, so they land as **one PR** with R1–R7, and R8 follows as
its own PR once the tools are on master. That PR changes `McpServer.java` and `McpStdio.java`, which are in
`.github/risk-paths.txt` (what agents may reach), so it needs `adl-reviewed`. It should say what a reviewer of that
part looks at: the approval paths (`waitsForUser`, `McpTasks.TOOLS`, the `McpStdio` task list) and the `WRITE`
kind for file moves.

Inside the PR, in this order: R2 and R4 (read only, smallest), R3, R1, R6, R5, R7.

## Tests

- `McpReadToolsTest` and `McpJsonRpcToolsTest`: each new tool's schema, argument checks, result shape and caps,
  over a fake bridge.
- `harness/FakeBridge`, `EditToolsTest` and `WindowlessToolsTest`: the native agent's new tools.
- `WindowlessMcpBridgeFxTest`: rename's dry run and its refusal of file moves, hierarchy and code actions without a
  window.
- An FX test that an `edit_buffer`-approval chat sees the rename's rows and that Reject changes nothing, and one
  that a stale `apply_code_action` id is refused.
- Languages: jdtls (Java) where the CI image has it, and pyright and typescript-language-server for a second and
  third server, so nothing assumes jdtls's answers. A test that skips when a server is missing gets its line in
  `scripts/ci/expected-skips-linux.txt`. The PR carries `full-ci` (it touches language-server paths).

## Later

- **Headless mode.** `editora mcp --project <dir>` over stdio: language servers for one folder, the same tools, no
  window and no FX stage. It is what makes these tools reachable from a terminal or CI, as IDE CLI is. It needs
  its own plan: start-up cost, the trust gate (`TrustStore`, risk path), which settings apply without a window,
  and how it shares a project with a running Editora.
- **Client-driven jdtls refactorings** (Extract Method, Move, Change Signature) with their choices as arguments,
  once R5 shows agents use code actions at all.
- **Debugger and profiler parity.** IDE CLI also reaches a running application's debugger and profiler. Editora's
  agents have the debugger (`debug_test`, `debug_step`, `evaluate`); a profiler tool would be new.

## As built

Where the build differs from the plan above, or settles what it left open:

- **Plan, then apply.** Every change tool goes through `McpBridge.planRename` / `planCodeAction` / `planFormat`,
  which work the change out and change nothing, then `applyChange`. `dry_run` answers with the plan; approval sits
  between the two. A code action is resolved once, for the preview, and applied as resolved.
- **The ADE card (D2)** shows each changed file's diff on the card itself, as `propose_edit`'s card does, rather than
  a "Show diff" link to the Diff pane: the card already renders diffs, and the user decides in one place.
- **The IDE window** asks with the Preview Refactoring list (`MultiSelectPicker`), a row per file; Esc rejects. A code
  action that also runs a server command gets a row for it, and unticking it rejects the whole change.
- **D3 in practice:** `changeNeedsApproval` asks for a change that moves files in every ADE mode except the ones that
  ask nothing (bypass, yolo, full access); a text-only change follows the chat's mode like `edit_buffer`.
- **Session folders** (`WindowlessMcpBridge`) write the files with a Local History copy each, and refuse a change that
  moves files or runs a server command: both need an IDE window's undo and command plumbing.
- **Code action ids** live in one table per server, shared by the per-request copies of `McpTools`, are good for 5
  minutes and are used once (a dry run keeps them).
- **The Editora Agent's tools (R7)** are `implementations`, `call_hierarchy`, `type_hierarchy`, `code_actions`,
  `apply_code_action` (picked by title) and `format_file`, in `harness/StructureTools`; each change asks the harness's
  own permission (`allowChange`) first.
- **The benchmark (R8)** is `harness/RefactorBenchProbeFxTest`, paid and opt-in (`-Deditora.refactor.bench=true`), an
  expected skip in CI. It differs from the plan: four tasks on a sample project (`samples/refactor-bench`, an order
  library whose names repeat on purpose so a text search finds more than the code means) rather than ten on this
  repository, two runs each rather than three, and three arms: **own** (Claude Code's own tools only), **before**
  (Editora's tools as they were before R1–R7, with the prompt of then) and **all**. Every run gets a fresh copy and
  a jdtls that has finished importing it before the clock starts (`ui/JdtlsBenchFolder`, a `WindowlessMcpBridge` as an
  ADE session folder has). Claude Code runs as `claude -p` with the MCP server over HTTP (`--mcp-config`), in a clean
  environment with no user settings (`--setting-sources ""`): its safe mode, which `ClaudeCli.isolate` uses for AI
  actions, drops `--mcp-config`'s servers. A run fails unless Editora's server connected with exactly its arm's tools.
  The Editora Agent's baseline is the agent without `StructureTools` and the prompt lines about them (a package-private
  `EditoraAgent` constructor; the app always offers them); it keeps the `rename_symbol` it had before. Each run's row
  goes to `target/refactor-bench/results.jsonl`, with the tools it called.

## Results (R8)

The first run, on 2026-12-16: Claude Code 2.1.346 with `sonnet`, on a shared Linux machine, two runs of each task in
each arm, averaged. *Input tokens* count every token the model read, cached or not (most were cached); *cost* is
Claude Code's own `total_cost_usd`; *time* is the whole `claude -p` run. Every run of every arm was right: the project
built, its tests passed and the task's check held (the decoys did not mislead it).

Claude Code as it ships, which keeps MCP tools out of the prompt until its `ToolSearch` finds them:

| Task | Arm | Input tokens | Output tokens | Cost | Time | Tool calls (Editora, new) |
|---|---|---:|---:|---:|---:|---|
| rename | own | 95,293 | 825 | $0.077 | 9 s | 3.0 (0, 0) |
| rename | before | 100,762 | 978 | $0.084 | 10 s | 4.0 (0, 0) |
| rename | all | 155,231 | 1,429 | $0.103 | 14 s | 6.0 (1.0, 0) |
| import | own | 111,788 | 626 | $0.064 | 8 s | 4.0 (0, 0) |
| import | before | 159,344 | 1,011 | $0.074 | 12 s | 7.0 (0.5, 0) |
| import | all | 126,024 | 839 | $0.069 | 9 s | 6.0 (0, 0) |
| callers | own | 63,461 | 304 | $0.052 | 4 s | 2.0 (0, 0) |
| callers | before | 66,688 | 414 | $0.058 | 5 s | 3.0 (0, 0) |
| callers | all | 67,921 | 440 | $0.060 | 5 s | 3.0 (0, 0) |
| implementations | own | 53,471 | 468 | $0.052 | 5 s | 1.5 (0, 0) |
| implementations | before | 42,779 | 526 | $0.049 | 5 s | 2.0 (0, 0) |
| implementations | all | 55,054 | 555 | $0.054 | 6 s | 2.5 (0, 0) |

The same with every MCP tool in the prompt from the start (`ENABLE_TOOL_SEARCH=false`,
`-Deditora.refactor.bench.eager=true`). That setting also puts Claude Code's own deferred tools in the prompt, so these
rows compare with each other and not with the table above:

| Task | Arm | Input tokens | Output tokens | Cost | Time | Tool calls (Editora, new) |
|---|---|---:|---:|---:|---:|---|
| rename | before | 216,271 | 854 | $0.153 | 10 s | 3.5 (0.5, 0) |
| rename | all | 277,539 | 930 | $0.163 | 11 s | 5.5 (2.5, 1.0) |
| import | before | 212,119 | 543 | $0.071 | 7 s | 3.5 (0, 0) |
| import | all | 271,669 | 941 | $0.080 | 10 s | 6.0 (1.5, 0) |
| callers | before | 139,651 | 333 | $0.061 | 4 s | 2.0 (0, 0) |
| callers | all | 197,044 | 467 | $0.069 | 5 s | 3.0 (2.0, 0) |
| implementations | before | 138,900 | 555 | $0.060 | 6 s | 2.0 (0, 0) |
| implementations | all | 146,734 | 484 | $0.060 | 6 s | 2.0 (0, 0) |

What the numbers say:

- **On this project the tools saved nothing.** With every tool offered, Claude Code used as many or more tokens than
  with its own tools alone: +63% input tokens on the rename, +7% on the callers, about the same on the
  implementations. It never called `call_hierarchy`, `lsp_implementations` or `code_actions`: `grep` over twenty files
  answered as well: it read the hits, and the static import and the second `rateFor` did not mislead it.
- **As it ships, Claude Code hardly sees the tools.** In every run with Editora's server it called `ToolSearch`, then
  did the work with Bash (`grep`, `sed`) anyway. Those lookups, and Editora calls it did not need (`open_file` in the
  renames), are what the Editora arms cost more for.
- **With the tools up front it renames with `rename_symbol`** (once in each rename run, after `open_file`), but still
  builds with Bash to check, so the run costs more, not less (+28% input tokens against the arm before).
- **The new tools cost about 2,300 tokens a request** where a client puts every tool in the prompt: 8 of the 42
  tools Editora lists, 8,100 of the 31,100 characters of `tools/list`.
- **No number for the website yet** ([D6](#decisions)). The Netflix result came from large Java and Kotlin codebases,
  where a search returns hundreds of hits and a rename by `sed` is a risk. The next run should be there: the same
  harness on this repository (R8 as first planned), with tasks whose text search is long or wrong. The Editora
  Agent's numbers are still to come; with a key it is one command:
  `EDITORA_AGENT_API_KEY=… ./mvnw test -Dtest='RefactorBenchProbeFxTest#editoraAgent' -Dgroups=probe
  -Deditora.refactor.bench=true -Deditora.refactor.bench.runs=2`.

## Decisions

adl took every recommendation on 2026-12-16.

| # | Question | Taken |
|---|---|---|
| D1 | Tool names: new names (`rename_symbol`, `call_hierarchy`, …) or an `lsp_` prefix for all? | Keep `lsp_` for the pure lookups (R2), as today, and plain verbs for the rest, matching the harness's `rename_symbol`. |
| D2 | What the user approves for a multi-file change in an ADE chat: a new card with the rename's rows, or the IDE's Rename Preview dialog? | A card in the transcript, as `propose_edit`'s, with the rows and Accept/Reject; "Show diff" opens the change in the Diff pane. The dialog would open in an IDE window the user may not be looking at. |
| D3 | Is a rename that moves files `WRITE` (asks in Auto mode) or `EDIT`? | `WRITE`. A file move is the part Undo may not bring back (`WorkspaceEditHazards`). |
| D4 | Add `lsp_declaration` too? | No, as above. Add it if a C/C++ user asks. |
| D5 | List the jdtls prompt actions in `code_actions` as "needs the user", or leave them out? | Leave them out until the arguments exist (Later). |
| D6 | Run R8 on Claude only, or also on Codex and the native Editora Agent? | Claude Code and the Editora Agent: both run here without another account. |
