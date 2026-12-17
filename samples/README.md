# Editora sample corpus

A curated, feature-organized set of text samples for **manual** smoke-testing and demoing Editora.
Open the relevant file and exercise the feature; this is a human dev aid, not part of the automated
test suite (the FX/unit tests in `src/test` cover behavior). One lightweight guard test —
`com.editora.SamplesCorpusTest` — keeps this manifest honest: every committed sample must be listed
here, and every path listed here must exist.

> Tip: open the whole `samples/` folder as a project (`mvn javafx:run -- --project samples` or
> File → Open Folder) to browse it with the Project tool window.

This corpus contains **deliberately broken / unusual** files (a bad Mermaid diagram, merge-conflict
markers, misspellings, non-UTF-8 encodings). That is intentional — see *Conventions* at the bottom.

## syntax/ — one file per language (highlighting + folding)

Open and confirm TextMate highlighting and fold chevrons. Every programming-language sample is a
complete program of roughly 40–80 lines built around the same small "shelf of items" example, and
each one opens with a comment listing the constructs it covers (comments of every style, strings
with escapes, numbers, types, control flow), so a missing color is easy to spot and the same idea
can be compared across languages. They are long enough for comment toggling (`M-;`), spell check in
comments, Go to Symbol and the Structure outline. `SamplesCorpusTest` fails if a bundled grammar
has no sample anywhere in the corpus.

`samples/syntax/Sample.java`, `samples/syntax/sample.py`, `samples/syntax/sample.ts`,
`samples/syntax/sample.tsx`, `samples/syntax/sample.go`, `samples/syntax/sample.rs`,
`samples/syntax/sample.c`, `samples/syntax/sample.cpp`, `samples/syntax/Sample.cs`,
`samples/syntax/Sample.kt`, `samples/syntax/sample.scala` (Scala 3 optional braces with `end` markers, plus
a Scala 2 brace object), `samples/syntax/sample.clj` (Clojure: a namespace, a protocol and records, a
macro, character and regex literals), `samples/syntax/sample.php`, `samples/syntax/sample.rb`,
`samples/syntax/sample.lua`, `samples/syntax/sample.dart` (Dart: a sealed class with a switch expression,
a mixin, an enhanced enum, an extension, factory and named constructors, raw and multi-line strings),
`samples/syntax/sample.ex` (Elixir: modules, a protocol and its implementation, a struct, a GenServer,
guards, pipes, sigils, heredocs, binaries and a comprehension), `samples/syntax/sample.html.eex` (EEx: a
Phoenix view's HTML with Elixir in `<%= %>`, a loop and a comment), `samples/syntax/sample.heex` (HEEx:
`{@assigns}`, `:if`/`:for` attributes, components and slots, `<%!-- --%>`),
`samples/syntax/sample.html`, `samples/syntax/sample.css`,
`samples/syntax/sample.json`, `samples/syntax/sample.jsonl` (JSON Lines: one value per line, of every
kind), `samples/syntax/sample.yaml`, `samples/syntax/sample.xml`,
`samples/syntax/sample.toml`, `samples/syntax/sample.sql`, `samples/syntax/sample.sh`,
`samples/syntax/sample.ps1`, `samples/syntax/sample.bat`, `samples/syntax/sample.groovy`,
`samples/syntax/sample.ini`, `samples/syntax/sample.js` (JavaScript, via the TypeScript grammar),
`samples/syntax/sample.jsx` (JSX, via the TSX grammar), `samples/syntax/sample.astro` (Astro: a
frontmatter script fence, a template, and style/script blocks), `samples/syntax/sample.tf`
(Terraform/HCL), `samples/syntax/Dockerfile` (matched by filename)

`samples/syntax/sample.tsx` declares its own minimal JSX types instead of importing React, so a
language server reports no missing-module error when the corpus is opened without `node_modules`.

Plain-text developer formats: `samples/syntax/sample.patch` (unified diff — added/removed lines
tint green/red), `samples/syntax/Makefile` (recipe lines are real tabs), `samples/syntax/justfile`,
`samples/syntax/sample.proto`, `samples/syntax/sample.graphql`, `samples/syntax/sample.properties`
(both `=`/`:` separators, escapes, backslash continuations), `samples/syntax/sample.mw` (a
**Markwhen** timeline — dates/ranges/`#tags`/`#`-header sections + `//` comments; also has an
Editor/Split/Preview toggle that renders the timeline). There is deliberately no
`.gitattributes` sample — a real one would change Git's behavior for this folder (see
*Conventions*); open any repo's `.gitattributes` to see that grammar. The ignore-file grammar
(`.gitignore` and friends) is covered by `samples/dockerfile/.dockerignore` for the same reason.

## folding/ — nested fold regions

- `samples/folding/deeply-nested.json` — collapse/expand several nested levels; the gutter chevrons
  and the Structure outline should mirror the nesting.

## navigation/ — sticky scroll, fold levels, outline, related files

- `samples/navigation/Warehouse.java` — a deliberately long (about 240 lines), deeply nested class:
  the one file in the corpus with enough height and depth for **sticky scroll** (scroll into
  `Aisle.Shelf.Bin.take` and four scopes stay pinned), **Fold Level 1–5**, **Fold / Unfold
  Recursively**, **Go to Parent Fold**, the **Structure** outline, **Narrow to Defun**, the
  **minimap**, and **bracket pair colorization** (the `nested` method has six depths on one line). It
  compiles and runs (`java samples/navigation/Warehouse.java`).
- `samples/navigation/geometry.h` + `samples/navigation/geometry.c` — a header/implementation pair
  for **Go: Related File**. The other related-file pairs live where they are also useful for
  something else: the web trio under `web/`, and each build-tool project's source + test file.

## indent/ — auto-indent, smart backspace, closer re-align

- `samples/indent/braces.c` — Enter after `{` indents a level; typing `}` re-aligns to the opener.
- `samples/indent/blocks.py` — Enter after `:` indents; smart backspace on a blank indented line
  jumps back to the end of the previous line.

## editing/ — Emacs-style editing commands (content-dependent)

Fixtures for the editing commands where the *content* is the test. Set the keymap to **Emacs**.

- `samples/editing/tabs.txt` — a block of tab-indented lines and a block of space-indented lines. Select
  one, then run *Edit: Untabify Region* (tabs → spaces) or *Edit: Tabify Region* (spaces → tabs). Turn on
  *Toggle Whitespace* to see which is which; the mixed block at the bottom checks the tab-then-spaces rule.
- `samples/editing/align.txt` — assignment / key-value / comment blocks. Select a block and run
  *Edit: Align Regexp* with `=`, `:` or `//`. The already-uneven block shows that it pads to the widest
  match rather than collapsing existing whitespace (so it's idempotent).
- `samples/editing/fill.txt` — long paragraphs for **auto-fill**. Turn on *View: Toggle Auto-Fill*, set a
  small fill column (`C-x f`, e.g. 40), then keep typing past the margin and watch lines wrap at a word
  boundary; the indented paragraph confirms the wrap keeps the indent. `M-q` reflows a whole paragraph.

The other Emacs commands are keystroke-driven and need no special fixture — open any buffer and exercise
them: kill ring (`C-k`/`C-y`/`M-y`), rectangles (`C-x r …`), narrowing (`C-x n n`/`C-x n w`), query-replace
(`M-%`), the mark ring (`C-SPC`/`C-x C-SPC`), occur (`M-s o`), and the `C-u` prefix argument
(`C-u 5 C-n`). Abbreviations need a dictionary — define one with `C-x a g`, then expand with `C-x a e`.

## markdown/ — preview, editing, links, lint, exports

Open the folder as a project for the project-wide features (link completion, wiki links, Backlinks,
link updates on rename, *Markdown Lint: Lint Project*). Every file here except the two lint files and
`format-me.md` lints clean with the default rules; those three are broken on purpose and say so.

- `samples/markdown/gfm.md` — toggle preview (Editor/Split/Preview): bold/italic/code, a task list
  with real checkboxes, a column-aligned table, a fenced code block, and a shields.io SVG **badge**
  (exercises the SVG rasterizer; needs the network).
- `samples/markdown/extras.md` — everything `gfm.md` leaves out: YAML front matter, footnotes (reference
  and inline), strikethrough, inserted text, an autolink, nested and task lists, nested block quotes,
  an indented code block, and **local** images (`../images/…`, so the preview needs no network).
  Five heading levels make it the file for the outline and *Markdown: Insert/Update Table of Contents*.
- `samples/markdown/syntax.md` — the extended syntax: GitHub alerts (`> [!NOTE]` … `[!CAUTION]`), emoji
  shortcodes, `==highlight==`, superscript `^2^` and subscript `H~2~O`, and definition lists. Compare
  the preview with the HTML, Word, OpenDocument and PDF exports.
- `samples/markdown/math.md` — inline `$…$` and block `$$…$$` math, `\(…\)` and `\[…\]`, a ```` ```math ````
  fence, LaTeX that Markdown must leave alone (`\{`, `\,`, `*`, `\\`), and dollars that are not math
  (prices, `$HOME` in prose, code spans, escaped `\$`). Needs `mathSupport`.
- `samples/markdown/mermaid-in-markdown.md` — a fenced `mermaid` block renders inline (needs `mmdc`).
- `samples/markdown/preview.md` — the preview workout: front matter shown as a table, the safe HTML
  subset (`<kbd>`, `<br>`, `<sub>`/`<sup>`, `<details>`, `<img>`, a centred paragraph), clickable task
  boxes, click-to-enlarge images, a missing image (alt text), a remote badge for the *Remote images*
  setting (Ask shows a Load bar), long inline code that wraps, a wide table and a long code line that
  scroll sideways, and numbered footnotes. Also the file for text selection, Copy and Find in the preview.
- `samples/markdown/editing.md` — a playground for the editing commands: the format bar, list
  continuation, Tab/Shift-Tab on list items, renumbering, task toggles, heading promote/demote, table
  tools (reformat, move, sort — numbers, text, an empty cell and CJK), wrapping lines in a fence or a
  quote, link tools, footnotes, a `<!-- toc -->` block to fill, and smart typography.
- `samples/markdown/format-me.md` — deliberately messy (setext headings, mixed bullets, out-of-order
  numbers, mixed emphasis styles, a ragged table, missing blank lines, trailing spaces): run
  *Markdown: Format Document*, then undo. The repo `.editorconfig` keeps its trailing spaces.
- `samples/markdown/structure.md` — TOML (`+++`) front matter, a setext heading, lists and quotes that
  fold, a four-backtick fence holding a three-backtick one, a tilde fence, headings hidden in an HTML
  comment and found again inside `<details>`, the source styling of `[ ]`/`[x]` and bare URLs, and
  heading levels for the outline, the heading breadcrumb, *Project: Go to Markdown Heading…* and
  *Markdown: Number Headings*.
- `samples/markdown/links.md` — every link Editora follows: `#heading` in the same file,
  `other.md#heading`, `<…>` and `%20` paths, a URL with parentheses, autolinks, a titled link, HTML
  `href`/`src`, and reference links. Rename `extras.md` to see the links to it offered for updating.
- `samples/markdown/notes/index.md`, `samples/markdown/notes/ideas.md`,
  `samples/markdown/notes/archive/old-plan.md`, `samples/markdown/notes/a note with spaces.md` — **wiki
  links**: `[[note]]`, `[[note|label]]`, `[[note#heading]]`, `[[#heading]]`, an embed `![[…]]`, a note
  found by name in a sub-folder, and the forms that are not wiki links (code, glued to a word, `\|` in
  a table). Try *Markdown: Show Backlinks*, completion after `[[`, and renaming `ideas.md`.
- `samples/markdown/lint.md` — **Markdown lint**: trips each of the first 16 rules exactly where a comment
  says so (MD001 … MD052), shows a `markdownlint-disable` directive suppressing one, and has a long
  line for the optional MD013. Try the quick fixes, then undo. It is deliberately malformed — the
  repo `.editorconfig` exempts it from the final-newline rule so saving it does not "repair" MD047.
- `samples/markdown/lint-more.md` — the rules added later, each tripped once where the text says so
  (MD003 … MD058) plus Editora's own `LINK001` (missing file), `LINK002` (missing heading in another
  file) and `LINK003` (unresolved wiki link); MD013 and MD033 are off by default, switch them on to see
  them. Deliberately malformed.
- `samples/markdown/lint-config/.markdownlint.jsonc`, `samples/markdown/lint-config/configured.md` — a
  project lint config with comments, a rule alias and rule options, applying to that folder only: line
  length on at 100 columns, repeated headings allowed. Edit and save it to see open files re-linted.
- `samples/markdown/clipboard.html` — open in a browser, select all, copy, and paste into a Markdown
  buffer (or *Markdown: Paste as Markdown*): a heading, links, emphasis, a table with merged cells,
  nested lists, a definition list and code arrive as Markdown.
- `samples/markdown/component.mdx` — `.mdx` (like `.Rmd` and `.qmd`) opens as plain Markdown.

## mermaid/ — standalone diagrams + lint

- `samples/mermaid/flowchart.mmd` — a valid diagram; preview renders it (needs `mmdc`).
- `samples/mermaid/invalid.mmd` — intentionally broken; `maid` should draw lint squiggles.

## markwhen/ — timeline + calendar + JSON export

`samples/syntax/sample.mw` already covers the basic timeline; this one is day-level so the alternate
views are worth exercising.

- `samples/markwhen/roadmap.mw` — a dated roadmap with `#tag` colors and `#`/`##`-header sections. The
  3-mode preview renders the **timeline**; **Switch to Calendar View** (`markwhen.toggleView`) shows the
  month-grid with tag-colored chips on each covered day; **Export to JSON** (`markwhen.exportJson`) writes
  the parsed tree. Right-click the preview for Export-to-PDF / Print too.

## diagrams/ — Graphviz DOT + PlantUML preview

- `samples/diagrams/graph.dot` — a Graphviz digraph; the 3-mode preview renders it (needs the `dot` CLI).
- `samples/diagrams/sequence.puml` — a PlantUML sequence diagram; preview renders it (needs `plantuml`).

## typst/ — Typst document preview (multi-page)

All need the `typst` CLI; the 3-mode preview renders one image per page, stacked. Export to PDF is native
single-file; print paginates the pages. Every sample is **package-free** (no `@preview` imports), so it
compiles offline. They cover Typst's common document types:

- `samples/typst/report.typ` — a general two-page document (prose, headings, a list, inline + block math,
  a small table) — good for the list-continuation and format-bar editing too.
- `samples/typst/math.typ` — **mathematics**: inline + display equations, matrices, systems, calculus, symbols.
- `samples/typst/tables.typ` — **tables**: a styled header/footer table + a zebra-striped one (`#table`).
- `samples/typst/code.typ` — **code**: syntax-highlighted fenced blocks (Rust/Python/Typst) + inline raw.
- `samples/typst/bibliography.typ` — **bibliographies**: `@cite` references + an auto-generated list from
  `samples/typst/refs.bib` (resolves because the preview compiles with `--root` = the file's folder).
- `samples/typst/slides.typ` — **slides**: a native 16:9 multi-page deck (colored pages, big text) — one
  `#pagebreak()` per slide, so the preview shows several stacked page images.
- `samples/typst/shapes.typ` — **visualizations**: native drawing primitives (rect/circle/polygon/curve) +
  a hand-drawn bar chart (rich charts/diagrams use packages like cetz, kept out to stay package-free).

### packages/ — samples that use `@preview` packages (need a one-time network fetch)

These exercise Typst's package system: on first render `typst` downloads the package from the registry and
caches it (`~/Library/Caches/typst/` on macOS, `~/.cache/typst/` on Linux; offline afterward). Offline + not-yet-cached → the preview shows
the download error. Package versions are pinned to ones that compile with typst 0.15.

- `samples/typst/packages/fletcher-diagram.typ` — an arrow/node diagram (`@preview/fletcher`).
- `samples/typst/packages/cetz-drawing.typ` — a hand-drawn tree diagram on a canvas (`@preview/cetz`).
- `samples/typst/packages/lilaq-chart.typ` — a plotted sine/cosine chart (`@preview/lilaq`).
- `samples/typst/packages/polylux-slides.typ` — a 3-slide deck (`@preview/polylux`); the preview stacks 3 pages.

## structured/ — JSON/JSON Lines/YAML/TOML/XML tree + OpenAPI docs preview

- `samples/structured/config.json` — the 3-mode preview renders a collapsible, type-colored tree.
- `samples/structured/config.yaml` — same data as YAML; the preview tree is identical.
- `samples/structured/config.toml` — same data as TOML.
- `samples/structured/events.jsonl` — JSON Lines (also `.ndjson`): the preview is a list of the records, each
  keyed by its line number.
- `samples/structured/broken.jsonl` — the lines that are not exactly one JSON value are squiggled (a trailing
  comma, two records on one line, a record split over two lines); the preview names the first one with a link
  to it.
- `samples/structured/config.xml` — same data as XML; the preview renders a collapsible DOM tree
  (tags + attributes + text, text-only elements inlined).
- `samples/structured/petstore.yaml` — an OpenAPI 3 spec; the preview auto-renders browsable API docs
  (toggle to the raw tree with `structured.toggleView`).

## svg/ — SVG image preview

- `samples/svg/shapes.svg` — edit the XML source and the 3-mode preview re-renders the image live (JSVG).

## web/ — HTML live preview + related files

- `samples/web/widget.html` + `samples/web/widget.css` + `samples/web/widget.js` — a small counter
  page split over three files. Open the HTML file and use its floating browser icon for the **live
  preview**, then edit the stylesheet or the script. The shared base name makes **Go to Related
  File** cycle between the three. (`samples/syntax/sample.html` is the single-file version, with
  embedded `<style>` and `<script>` blocks for the grammar switch.)

- `samples/web/widget.html` is also for **debugging in a browser**. With it active, press F5 (Debug:
  Start / Continue): Editora serves the folder as the live preview does and opens the page in Chrome, Edge
  or Firefox under the debugger (**Debug web pages in** on the JavaScript card of Settings → Debugging;
  Firefox needs vscode-firefox-debug from its own card's Install…). A breakpoint in `render()` in
  `samples/web/widget.js` stops as the page loads, with `count` in Variables. One on the `count += …` line
  stops each time you click + or −. Stop closes the browser.

## crontab/ — crontab schedule preview

- `samples/crontab/deploy.crontab` — jobs, `@reboot`, an env assignment, and a deliberately out-of-range
  line. The 3-mode preview decodes each schedule into English + shows the next run times; the bad line
  turns red.

## fstab/ — fstab mount preview

- `samples/fstab/sample.fstab` — device specs (UUID/LABEL/path/CIFS), swap, tmpfs, and a deliberately
  broken 2-column line. The 3-mode preview decodes each mount into plain English (device, mount point,
  filesystem, options, fsck/dump); the broken line turns red.

## systemd/ — systemd unit preview

- `samples/systemd/backup.timer` — the 3-mode preview decodes `OnCalendar=Mon..Fri *-*-* 02:30:00` into
  English ("At 02:30, Monday through Friday") + the next run times, and glosses `Persistent`/`Unit`/etc.
- `samples/systemd/backup.service` — each directive glossed in plain English (ExecStart, Type, User,
  After/Wants, RestartSec, WantedBy).

## ssh/ — SSH client-config preview

- `samples/ssh/ssh_config` — global defaults + per-`Host` blocks; the preview shows a one-line connection
  summary per host ("Connects to example.com on port 2222 as deploy, key …, via jump host bastion") plus
  option glosses.

## dockerfile/ — Dockerfile stage preview

- `samples/dockerfile/Dockerfile` — a multi-stage build; the preview shows a per-stage digest (base image,
  exposed ports, workdir, user, entrypoint/command, health check, build-step count).
- `samples/dockerfile/.dockerignore` — the **ignore-file grammar** (comments, globs, `**`, a `!`
  negation, a character class, an escape). Every dotfile ending in `ignore` uses it. A `.dockerignore`
  is inert here, which a real `.gitignore` would not be.

## github-actions/ — GitHub Actions workflow preview

- `samples/github-actions/ci.yml` — a workflow (detected by content: top-level `on:` + `jobs:`, so it
  renders the workflow digest instead of the generic YAML tree). The preview lists the triggers in plain
  English ("push to main, develop", "pull request to main", the `schedule:` cron decoded), then each job
  with its runner, `needs`/`if`, and ordered steps.

## config/ — config-file grammars (highlighting only)

Bundled TextMate grammars for common config formats that aren't "core languages," so they aren't in
`syntax/`. Open each and confirm highlighting loads. Several are recognized by **name + location** (not
extension), so the enclosing `etc/`, `network/`, `debian/` dirs matter — don't flatten them. All are
inert samples (fake values, not real system files).

- `samples/config/sample.env` — dotenv (`.env`): `KEY=value`, quotes, `${VAR}` refs, `export`.
- `samples/config/sample.gitconfig` — git-config: `[section]` headers, `key = value`, subsection strings.
- `samples/config/Caddyfile` — Caddy web-server config (site blocks, directives).
- `samples/config/sample.desktop` — XDG `.desktop` entry (`[Desktop Entry]` keys).
- `samples/config/example.sources` — Debian **deb822** APT sources (RFC822 paragraphs).
- `samples/config/etc/hosts` — `/etc/hosts` (matched only under an `etc/` dir).
- `samples/config/etc/apt/sources.list` — classic one-line APT `sources.list` (apt-sources grammar).
- `samples/config/etc/network/interfaces` — Debian ifupdown config (matched under a `network/` dir).
- `samples/config/debian/changelog` — Debian packaging changelog (matched under a `debian/` dir).
- `samples/config/requirements.txt` — pip requirements: names, extras, specifiers, markers, `-r`/`-c`/`-e` options (by file name: `requirements*.txt`, `constraints*.txt`, `requirements.in`).

## hex/ — hex viewer (binary files)

- `samples/hex/sample.bin` — a small binary blob (magic bytes, embedded ASCII, control + high bytes, and
  NUL separators). A file detected as binary by content opens in the read-only **hex viewer** (`offset |
  hex | ASCII`) instead of dumping bytes as text. `view.openAsHex` force-opens any file this way.

## pdf/ — PDF viewer

- `samples/pdf/sample.pdf` — a 2-page PDF; opens in the read-only page viewer (◀/▶ navigation + zoom, PDFBox).

## todo/ — TODO/FIXME highlighting

- `samples/todo/markers.java` — one line per built-in keyword, each in its own color and its own
  group in the TODO tool window: `TODO` (amber), `FIXME` (red), `HACK` (orange), `NOTE` (blue), `XXX`
  (magenta) and `DONE` (green, the "marked done" state). Two decoys (`todo`, `TODOS`) must **not**
  match, and a string literal and a block comment show that both are scanned.

## spell/ — spell check

- `samples/spell/prose-typos.md` — prose: every word is checked; misspellings get red squiggles.
- `samples/spell/code-comment-typos.java` — code: only comment/string words are checked, not
  identifiers.

## search/ — Find in Files

- `samples/search/alpha.txt`, `samples/search/beta.txt` — both contain `needle` and a shared `TERM`;
  use them to test multi-file results, case sensitivity, and whole-word.
- `samples/search/regex-cases.txt` — regex patterns plus a multibyte `é` to verify ripgrep
  byte→char column mapping.
- `samples/search/replace-cases.txt` — the in-file find bar's **replace** paths: regex capture groups
  (`$1`/`$2`), `$` staying literal in non-regex mode, a bad group reference leaving the buffer alone,
  **preserve case** (`AB`) including per-segment `snake_case`, and **find in selection** (`Sel`) with a
  marked block plus decoys outside it. Each section states the query and the expected result inline.

## csv/ — CSV/TSV grid, rainbow columns, delimiter detection

Open any file and confirm: per-column **rainbow** editor coloring, the status-bar **"Field N of M"**
segment (click it to copy as a Markdown table), and the **CSV grid** tool window (bottom stripe) with
its row-count × column-count profiler and click-a-cell → jump. The delimiter is auto-detected from the
first line, so the extension need not match the separator.

- `samples/csv/people.csv` — plain comma CSV; mixed numeric (`id`/`salary`) and text columns exercise
  the grid's type profiler (right-aligned numbers) and content-fit column widths.
- `samples/csv/data.tsv` — **tab**-separated (real tabs); detected as TSV.
- `samples/csv/european.csv` — **semicolon**-delimited (the European convention).
- `samples/csv/pipe-delimited.csv` — **pipe**-delimited content in a `.csv` file (delimiter
  auto-detection picks `|`).
- `samples/csv/quoted.csv` — RFC-4180 edge cases: quoted fields with embedded commas, a `""` escaped
  quote, a **leading-zero** ZIP (`07030` — stays text on export, not `7030`), and a field with an
  **embedded line break** (a multi-line field, so the grid opens read-only — a data row no longer maps
  1:1 to a physical line).
- `samples/csv/ragged.csv` — deliberately **inconsistent** row widths (2–5 fields against a 4-column
  header); the grid tints the ragged rows and the summary appends "· N inconsistent". Try **Align**
  (`csv.align`) then **Shrink** (`csv.shrink`) — it refuses on a multi-line-field file but works here.

## editorconfig/ — EditorConfig overrides (hermetic)

A self-contained tree with its own `root = true` so it does not inherit the repo's `.editorconfig`.

- `samples/editorconfig/.editorconfig` — the fixture rules.
- `samples/editorconfig/two-space.py` — should use 2-space indent.
- `samples/editorconfig/tabs.go` — should use tabs.

## run/ — Run a file (gutter ▶)

- `samples/run/Makefile` — a green ▶ appears in the gutter on every rule target (`all`/`greet`/
  `build`/`test`/`clean`); click it to run `make <target>` in the Run tool window. The variable
  assignment, `.PHONY` line, and `%.o` pattern rule deliberately get **no** glyph. "Run File"
  (right-click / `C-c r`) runs the default goal (bare `make` → `all`). Every recipe is a harmless
  `@echo`, so running any target is instant and side-effect-free. (Needs the LSP feature on — the Run
  affordance rides that gate — and `make` on `PATH`.)
- `samples/run/hello.java` — a Java 25 **compact source file** (JEP 512): a top-level `void main`, no
  class. A ▶ appears on the `void main(` line; running needs JDK 25 on `PATH`.
- `samples/run/hello.py` — a Python script; the ▶ sits on the `if __name__ == "__main__":` guard
  (needs `python3` on `PATH`).
- `samples/run/hello.sh` — a shell script; the ▶ sits on the first line and runs the file with `bash`
  (shell Run follows the Bash LSP toggle).
- `samples/run/shebang-script` — **no file extension**: the `#!/usr/bin/env python3` first line is
  what makes it Python. Check the status-bar language, the highlighting and the ▶.
- `samples/run/debug.py` — a script worth **debugging** (needs the Python adapter, Settings →
  Debugging): locals, a loop, nested calls, a dictionary that grows, and a caught exception. Lines
  marked `break here` suggest where to try a plain breakpoint, a conditional one (`n == 15`), a
  logpoint, a watch on `total`, step-into, and set-value. `samples/run/hello.java` is the Java
  equivalent for a first breakpoint.

- `samples/run/Hello.kt` — a lone **Kotlin program** (a top-level `fun main`, no build): the ▶ on the
  `fun main(` line compiles it with `kotlinc` into a cached jar and runs it with `java -jar`; F5 does the same
  under the Kotlin debugger, with a first breakpoint (the frame reads `Hello.main`) and one inside a lambda
  (`Hello.main { lambda }`). Needs `kotlinc` (`KOTLIN_HOME`, `PATH` or SDKMAN).
- `samples/run/hello.main.kts` — a **Kotlin script**: the ▶ sits on the first line and runs it with
  `kotlinc -script`, from the top; F5 debugs it the same way.

## debug/ — one shelf project per debugger (breakpoints, stepping, values, threads)

- `samples/debug/java/pom.xml` — a standalone **Java 25 Maven** project (not a `<module>` of the root
  pom) built to try every breakpoint kind on, in ~220 lines across six classes. Open the folder as a
  project, wait for jdtls to import it, open `Main.java` and Debug ▶ `main`. Every suggested spot is a
  `break here` comment; `mvn -q compile exec:java` runs it outside Editora, `mvn test` runs the tests.
  - `samples/debug/java/src/main/java/com/example/shelf/Main.java` — the entry point. A first plain
    breakpoint, **set-value** on the static `limit` field, **hot code replace** (pause on the
    `greeting()` call, edit its text, save, step over), and the `crash` program argument for an
    **uncaught exception** (any other argument is parsed, a word is a *caught* one).
  - `samples/debug/java/src/main/java/com/example/shelf/Shelf.java` — the `checkout` loop: a **watch**
    on `total`, a **logpoint**, a growing `TreeMap`, step-into on `Pricing.discountFor`, a breakpoint
    **inside a stream lambda**, and `parseQuantity` with a caught `NumberFormatException` (`err` in
    Variables, or an exception breakpoint on caught exceptions).
  - `samples/debug/java/src/main/java/com/example/shelf/Pricing.java` — a **conditional** breakpoint
    (`item.sku().equals("B-2")`) and a pattern-matching `switch` whose `Stacked` arm **recurses**, so
    the call stack shows nested `apply` frames with record-pattern locals.
  - `samples/debug/java/src/main/java/com/example/shelf/Restocker.java` — three named worker threads
    (`restock-1…3`): the **Threads** view, suspend-all vs one thread, and a **hit-count** breakpoint
    (the marked line runs 160 times).
  - `samples/debug/java/src/main/java/com/example/shelf/Item.java` + `samples/debug/java/src/main/java/com/example/shelf/Discount.java`
    — a record with a compact constructor (one hit per item built) and the sealed discount hierarchy.
  - `samples/debug/java/src/test/java/com/example/shelf/ShelfTest.java` — nine green JUnit 5 tests
    (one parameterized) for **Debug Test** from the test gutter ▶; a breakpoint is marked in the first.

- `samples/debug/clojure/deps.edn` — the same shelf as a standalone **Clojure CLI** project (four
  namespaces, a script and six green clojure.test tests, ~150 lines), for the JVM debugger on Clojure.
  Open the folder as a project, open `main.clj` and Debug ▶ `-main` (Run and Debug use `clojure -M -m
  shelf.main` in the project folder, with locals clearing disabled so every `let`/`loop` binding stays
  in Variables). Every suggested spot is a `break here` comment; `clojure -M:run` runs it outside
  Editora, `clojure -M:test` runs the tests (both aliases are in the Clojure CLI toolbar button's
  popup). Plain breakpoints only: this debugger does not evaluate conditions, hit counts or log
  messages yet, so the two spots where they would go are marked as such. Values show as their class
  (`PersistentArrayMap`, `Long`); expand one for its fields.
  - `samples/debug/clojure/src/shelf/main.clj` — the entry point: a first plain breakpoint, **Step
    Into / Step Out** on `greeting` (frames read `shelf.main/greeting`), stepping into `checkout`, and
    the `crash` program argument for an **uncaught exception** (`ex-info`; any other argument is parsed,
    a word is a *caught* one).
  - `samples/debug/clojure/src/shelf/core.clj` — the `checkout` **loop/recur**: `total` grows on every
    pass (a watch on it), `by-prefix` shows under its JVM name `by_prefix`, step-into on
    `pricing/discount-for`, a breakpoint **inside an anonymous fn** in a `filter`, and `parse-quantity`
    with a caught `NumberFormatException` (`err` in Variables, or the **Caught Exceptions** filter).
  - `samples/debug/clojure/src/shelf/pricing.clj` — discounts as maps: a `cond` hit once per item
    (where a conditional breakpoint would go) and `apply-discount`, whose `:stacked` arm **recurses**,
    so the call stack shows two `shelf.pricing/apply-discount` frames with their own `discount` and `price`.
  - `samples/debug/clojure/src/shelf/restock.clj` — three named worker threads (`restock-1…3`): the
    **Threads** view, one paused worker while the others run on, and a loop line that runs 160 times
    (where a hit-count breakpoint would go).
  - `samples/debug/clojure/dev/tally.clj` — a **script** with no `-main`: Run (gutter ▶) loads it by
    path from the project folder, Debug stops at breakpoints on its **top-level forms**, and `item` is
    nil on the third pass.
  - `samples/debug/clojure/test/shelf/core_test.clj` — six green clojure.test tests, run with
    `clojure -M:test` (cognitect's test-runner, a git dependency fetched on first run); a breakpoint is
    marked in the first.

- `samples/debug/go/go.mod` — the same shelf as a standalone **Go module** (five files, ~170 lines),
  for debugging Go on Delve (Settings → Debugging → Go; Install there runs `go install` for Delve).
  Open `main.go` and press F5: Delve builds the package and stops at your breakpoints (Run File, the gutter
  ▶, builds it the same way and runs it in the Run console). Every suggested
  spot is a `break here` comment. `go run .` runs it outside Editora, `go test` runs the tests, and the
  `crash` program argument panics, which Delve stops on by itself.
  - `samples/debug/go/main.go` — the entry point: a first plain breakpoint, then Step Into `checkout`.
  - `samples/debug/go/shelf.go` — the `checkout` loop: a **watch** on `total`, a **logpoint**, a
    **conditional** breakpoint (`item.SKU == "C-2"`), a map that grows, and `parseQuantity` returning
    a wrapped error.
  - `samples/debug/go/pricing.go` — a `switch` hit once per big item, and `applyDiscount`, which
    **recurses** through a stacked discount, so the call stack shows two `main.applyDiscount` frames.
  - `samples/debug/go/restock.go` — three goroutines: the **Threads** view lists each, and a
    **hit-count** breakpoint on a line that runs 480 times.
  - `samples/debug/go/shelf_test.go` — four green tests and a benchmark: put the caret in one and use
    **Debug Test at Caret** (or F5) to debug that test alone.

- `samples/debug/bash/shelf.sh` — the same shelf as a **Bash** script (two files, ~120 lines), for
  debugging on bashdb (Settings → Debugging → Bash). Open it and press F5. Every suggested spot is a
  `break here` comment. Evaluate and watch bare names (`total`, not `$total`). `bash shelf.sh 3` totals three
  items, `bash shelf.sh word` reports a bad quantity, and `bash shelf.sh crash` ends on an unset variable.
  - `samples/debug/bash/shelf.sh` — a first plain breakpoint, Step Into `checkout`, a **watch** on `total`,
    a **logpoint**, an associative array that grows, and a nested loop for a **hit-count** breakpoint.
  - `samples/debug/bash/pricing.sh` — sourced by `shelf.sh`: Step Into crosses into this file, and a
    `case` takes a **conditional** breakpoint (`$quantity -gt 5`).

- `samples/debug/rust/Cargo.toml` — the same shelf as a standalone **Cargo** package (four files, ~200
  lines), for debugging Rust on CodeLLDB (Settings → Debugging → Rust; Install there fetches CodeLLDB).
  Open `src/main.rs` and press F5: Cargo builds it in the Debug console, then the debugger stops at your
  breakpoints (Run File, the gutter ▶, builds it and runs it in the Run console instead), with Strings, Vecs and maps shown as Rust values. Every suggested spot is a `break here`
  comment. `cargo run` runs it outside Editora, `cargo test` runs the tests, and the `crash` program
  argument panics, which stops the debugger where it happened.
  - `samples/debug/rust/src/main.rs` — the entry point: a first plain breakpoint, then Step Into `checkout`.
  - `samples/debug/rust/src/shelf.rs` — the `checkout` loop: a **watch** on `total`, a **logpoint**, a
    **conditional** breakpoint in a closure (`item.sku == "C-2"`), a `BTreeMap` that grows, and
    `parse_quantity` returning an error; two tests for **Debug Test at Caret**.
  - `samples/debug/rust/src/pricing.rs` — a `match` hit once per big item, and `apply`, which **recurses**
    through a stacked discount, so the call stack shows two `apply` frames.
  - `samples/debug/rust/.vscode/launch.json` — **Debug: Start Configuration…** with CodeLLDB's `cargo`
    field: a `cargo build` of the program (its `crash` argument panics), and a `cargo test --no-run` test
    binary run on one test, named through a `promptString` input.
  - `samples/debug/rust/src/restock.rs` — three named threads (`restock-1…3`): the **Threads** view, and a
    **hit-count** breakpoint on a line that runs 480 times.

- `samples/debug/cpp/CMakeLists.txt` — the same shelf as a standalone **CMake C++** project (five files,
  ~150 lines), for debugging C++ on CodeLLDB (Settings → Debugging → Rust, C and C++; Install there fetches
  CodeLLDB). Open `src/main.cpp` and press F5: Editora configures a Debug build in `build/editora-debug`
  (after asking to trust the folder), builds it in the Debug console, then stops at your breakpoints (Run
  File, the gutter ▶, builds the project the same way and runs the program in the Run console), with
  `std::string`, `std::vector` and `std::map` shown as values. The `crash` program argument throws,
  which stops the debugger where it was thrown.
  - `samples/debug/cpp/src/main.cpp` — the entry point: a first plain breakpoint, Step Into `checkout`,
    and a caught `std::invalid_argument` for a word argument.
  - `samples/debug/cpp/src/shelf.cpp` — the `checkout` loop: a **watch** on `total`, a **logpoint**, a
    **conditional** breakpoint (`item.sku == "C-2"`) and a `std::map` that grows.
  - `samples/debug/cpp/src/pricing.cpp` — `apply` **recurses** through a stacked discount (`std::unique_ptr`).
  - `samples/debug/cpp/src/restock.cpp` — three threads: the **Threads** view, and a **hit-count** breakpoint
    on a line that runs 480 times.
  - `samples/debug/cpp/src/shelf.hpp` — the shared declarations (F5 here builds the project too).
  - `samples/debug/cpp/.vscode/launch.json` + `samples/debug/cpp/.vscode/tasks.json` — **Debug: Start
    Configuration…**: the same program on CodeLLDB (with a `pickString` input for its argument), on GDB's
    DAP mode (`"type": "gdb"`), and as Microsoft's `cppdbg` form; each builds first with the `build` task.
- `samples/debug/c/tally.c` — a **lone C file**: F5 compiles it with `cc -g -O0`, no project needed;
  a struct array, Step Into / Step Out on `subtotal`, a watch on `total`. Run File (the gutter ▶) compiles it
  the same way and runs it in the Run console, with its output and exit code.

- `samples/debug/csharp/Shelf.csproj` — the same shelf as a standalone **.NET 10 C#** project (four files,
  ~150 lines), for debugging C# on netcoredbg (Settings → Debugging → C#; Install there fetches netcoredbg).
  Open `Program.cs` and press F5: `dotnet build` runs in the Debug console (after asking to trust the
  folder), then the debugger stops at your breakpoints. `dotnet run` runs it outside Editora; the `crash`
  program argument throws an exception nobody catches, which stops the debugger where it was thrown.
  - `samples/debug/csharp/Program.cs` — the entry point (top-level statements): a first plain breakpoint,
    Step Into `Checkout.Run`, and a caught `ArgumentException` for a word argument.
  - `samples/debug/csharp/Checkout.cs` — the `Item` record and the checkout loop: a **watch** on `total`, a
    **logpoint**, a **conditional** breakpoint in a lambda (`item.Sku == "C-2"`), a `SortedDictionary` that grows.
  - `samples/debug/csharp/Pricing.cs` — a `switch` expression hit once per big item, and `Apply`, which
    **recurses** through a stacked discount, so the call stack shows two `Apply` frames.
  - `samples/debug/csharp/Restock.cs` — three named threads (`restock-1…3`): the **Threads** view, and a
    **hit-count** breakpoint on a line that runs 480 times.
  - `samples/debug/csharp/.vscode/launch.json` + `samples/debug/csharp/.vscode/tasks.json` — **Debug: Start
    Configuration…** with VS Code's `coreclr` form: the built `Shelf.dll`, a `pickString` input for its
    argument, and the `build` task (`dotnet build`) first.

- `samples/debug/ruby/shelf.rb` — the same shelf as a **Ruby** script (three files, ~100 lines), for
  debugging Ruby on rdbg, the debug gem Ruby 3.1 and later ship (Settings → Debugging → Ruby; Install there
  runs `gem install --user-install debug`). Open `shelf.rb` and press F5: it runs under rdbg, which stops at
  your breakpoints. `ruby shelf.rb` runs it outside Editora; the `crash` argument raises a `KeyError`.
  - `samples/debug/ruby/shelf.rb` — the `Item` struct and the checkout loop: a first plain breakpoint, a
    **watch** on `total`, a **logpoint**, a **conditional** breakpoint in a block, and a rescued `ArgumentError`.
  - `samples/debug/ruby/pricing.rb` — `Pricing.apply` **recurses** through a stacked discount.
  - `samples/debug/ruby/restock.rb` — three named threads: the **Threads** view, and a **hit-count**
    breakpoint on a line that runs 480 times.
  - `samples/debug/ruby/.vscode/launch.json` — **Debug: Start Configuration…** with VS Code's `rdbg` form: the
    script under rdbg with a `pickString` argument, and an attach to `rdbg --open --port 12345 shelf.rb`.

- `samples/debug/php/shelf.php` — the same shelf as a **PHP** script (two files, ~110 lines), for debugging PHP
  on Xdebug (Settings → Debugging → PHP; Install there fetches the PHP Debug adapter, which runs on Node.js;
  PHP needs the Xdebug extension, e.g. `php-xdebug`). Open `shelf.php` and press F5: PHP runs it with
  Xdebug on, and the debugger stops at your breakpoints. `php shelf.php` runs it outside Editora; the
  `crash` argument throws.
  - `samples/debug/php/shelf.php` — readonly-property `Item` objects and the checkout loop: a **watch** on
    `$total`, a **logpoint**, a **conditional** breakpoint, and a caught `InvalidArgumentException` (turn on
    **PHP: exceptions** in the Breakpoints view to stop where it is thrown).
  - `samples/debug/php/Pricing.php` — `Pricing::apply` **recurses** through a stacked discount.

- `samples/debug/python/pyproject.toml` — the same shelf as a small **Python** project (four modules and
  four green tests, ~165 lines), for debugging Python on debugpy (Settings → Debugging → Python; **Install:
  Python Language Support** installs debugpy). The `pyproject.toml` makes the folder a Python sub-project
  with a Pyright of its own; nothing needs installing, as the code and tests use only the standard library.
  Open `shelf.py` and press F5: the script runs under debugpy, which stops at your breakpoints. Every
  suggested spot is a `break here` comment. `python3 shelf.py` runs it outside Editora, `python3 -m unittest`
  (or `pytest`) runs the tests, and the `crash` argument raises a `KeyError` nobody catches, which the
  debugger stops on by itself (Uncaught Exceptions is on from the start). `samples/run/debug.py` is the
  single-file introduction.
  - `samples/debug/python/shelf.py` — the entry point and the checkout loop: a first plain breakpoint,
    **Set Value** on `limit`, a **watch** on `total`, a **logpoint**, a `Counter` that grows, a
    **conditional** breakpoint in a generator expression (`item.sku == "C-2"`), and a caught `ValueError`
    (turn on **Raised Exceptions** to stop where it is raised).
  - `samples/debug/python/pricing.py` — `discount_for`, hit once per big item (Step Out shows its
    `(return)` value in Variables), and `apply`, which **recurses** through a stacked discount, so the call
    stack shows two `apply` frames.
  - `samples/debug/python/restock.py` — three named threads (`restock-1…3`, held at a barrier so all three
    are in the **Threads** view at once), and a **hit-count** breakpoint on a line that runs 480 times
    (Python also takes `% 50` or `>= 100`).
  - `samples/debug/python/test_shelf.py` — four green `unittest.TestCase` tests, which pytest collects too:
    put the caret in one and use **Debug Test at Caret** (under pytest when it is installed, else under
    `python -m unittest`); a breakpoint is marked in the first.

- `samples/debug/node/package.json` — the same shelf as a standalone **TypeScript on Node.js** package (six
  files, ~180 lines), for debugging JavaScript and TypeScript on vscode-js-debug (Settings → Debugging →
  JavaScript; Install there fetches vscode-js-debug). Node.js 22.18 or newer runs the `.ts` files as they are
  (it removes the types itself), so there is nothing to build. Open `src/main.ts` and press F5: the Debug
  console's first line is the `node` command, then the debugger stops at your breakpoints. Every suggested
  spot is a `break here` comment. `npm start` runs it outside Editora and `npm test` runs the tests. A word
  argument is a caught error, and the `crash` argument throws a `SyntaxError` nobody catches (turn on
  **Uncaught Exceptions** in Debug: Exception Breakpoints… to stop on it). `npm install` fetches
  `@types/node`, which only the TypeScript server needs: until then it marks Node's modules and `process` as
  unknown.
  - `samples/debug/node/src/main.ts` — the entry point: a first plain breakpoint, Step Into `checkout`, a
    caught `RangeError` (`err` in Variables), the `crash` argument, and a top-level `await` of the restock.
  - `samples/debug/node/src/shelf.ts` — the `Item` type and the checkout loop: a **watch** on `total`, a
    **logpoint**, a `Map` that grows, a **lambda breakpoint** in a `filter` arrow function with a
    **condition** (`item.sku === "C-2"`), and `parseQuantity`, whose throw the **Caught Exceptions** filter
    stops on.
  - `samples/debug/node/src/pricing.ts` — a branch hit once per big item, and `applyDiscount`, which
    **recurses** through a stacked discount, so the call stack shows two `applyDiscount` frames.
  - `samples/debug/node/src/restock.ts` + `samples/debug/node/src/restock-worker.ts` — three named **worker
    threads** (`restock-1…3`), each its own row in Threads. A **hit-count** breakpoint sits on a line that
    runs 160 times in each worker. There is also an **async call stack**: past the `await`, `main.ts`'s own
    await shows below an async boundary.
  - `samples/debug/node/src/shelf.test.ts` — six green `node:test` tests (two in each of two `describe`
    blocks, two outside) for **Debug Test at Caret**; a breakpoint is marked in the first.
  - `samples/debug/node/tsconfig.json` — type checking only (`noEmit`), with `allowImportingTsExtensions` for
    the `./pricing.ts`-style imports that plain Node.js needs.
  - `samples/debug/node/.vscode/launch.json` — **Debug: Start Configuration…** with VS Code's `node` form:
    `src/main.ts` with a `pickString` argument, and the tests under `node --test` (`runtimeArgs`).

- `samples/debug/deno/deno.json` — a smaller shelf for **Deno** (three files, ~120 lines). The `deno.json`
  makes the folder a Deno project, so Run uses `deno run --allow-all`, and Debug adds `--inspect-wait` for
  vscode-js-debug to attach to (Deno on `PATH`, else `~/.deno/bin`). Open `main.ts` and press F5. Every
  suggested spot is a `break here` comment. `deno task start` runs it outside Editora, and `deno task test`
  runs the tests (it fetches `@std/assert` from JSR on the first run). `deno task crash` reads a missing
  file: Deno stops on that `NotFound` only with **Caught Exceptions** on, because its uncaught errors never
  reach the debugger. Editora has no Deno language server, so the TypeScript server underlines `Deno`,
  `import.meta.main`, the `.ts` imports and `@std/assert` — expected here, not a broken sample.
  - `samples/debug/deno/main.ts` — `Deno.args` and `import.meta.main`, a first plain breakpoint, the checkout
    loop (a **watch** on `total`, a **logpoint**, a **conditional** breakpoint `item.sku === "C-2"`), a caught
    `TypeError`, and three async tasks taking turns in `restock`, with a **hit-count** breakpoint on a line
    that runs 480 times.
  - `samples/debug/deno/pricing.ts` — discounts as a tagged union; `apply` **recurses** through a stacked
    one, so the call stack shows two `apply` frames.
  - `samples/debug/deno/main_test.ts` — four green `Deno.test` tests for **Debug Test at Caret**
    (`deno test --filter`, which matches top-level tests only); a breakpoint is marked in the first.

- `samples/debug/kotlin/settings.gradle.kts` — the same shelf as a standalone **Kotlin** project built with
  the **Gradle Kotlin DSL** (four files and five green JUnit 5 tests, ~150 lines). It is also the build-tools
  sample for Gradle's Kotlin DSL (`samples/build-tools/gradle/` is the Groovy DSL): open a file under it and the
  Gradle toolbar button appears, with the custom `hello` task under **Load all tasks…**. Open `Main.kt` and use
  **Debug: Debug via Build Tool**: Gradle starts the `run` task (the `application` plugin) under a suspended
  JVM and Editora's Kotlin debugger attaches, so breakpoints in every `.kt` file bind. F5 or the gutter ▶ on
  `Main.kt` compiles that one file on its own, which can't see the rest of the project. Every suggested spot is
  a `break here` comment. Plain breakpoints only: this debugger does not evaluate conditions, hit counts, log
  messages or expressions yet. `gradle run` runs it outside Editora, `gradle run --args=crash` ends on an
  uncaught exception, `gradle test` runs the tests (Gradle fetches the Kotlin plugin and JUnit on first use).
  - `samples/debug/kotlin/build.gradle.kts` — the `kotlin("jvm")` and `application` plugins, JUnit 5, and a
    custom `hello` task.
  - `samples/debug/kotlin/src/main/kotlin/shelf/Main.kt` — the entry point: a first plain breakpoint, Step
    Into `checkout`, `parseQuantity` with a caught `NumberFormatException` (`e` in Variables, or **Break on
    Caught Exceptions**), and the `crash` program argument for an **uncaught exception**, which stops where it
    is thrown.
  - `samples/debug/kotlin/src/main/kotlin/shelf/Shelf.kt` — the `Item` data class and the `checkout` loop: a
    **watch** on `total`, **hover** on `item.name`, a `TreeMap` that grows, and a breakpoint **inside a lambda**
    (the frame reads `Shelf.checkout { lambda }`).
  - `samples/debug/kotlin/src/main/kotlin/shelf/Pricing.kt` — a `when` hit once per big item, and
    `Pricing.apply`, which **recurses** through a stacked discount, so the call stack shows two `Pricing.apply`
    frames.
  - `samples/debug/kotlin/src/main/kotlin/shelf/Restock.kt` — three named threads (`restock-1…3`): the
    **Threads** view, and a line inside the thread lambda that runs 480 times.
  - `samples/debug/kotlin/src/test/kotlin/shelf/ShelfTest.kt` — five green JUnit 5 tests (one parameterized,
    two with backtick names such as ``fun `checkout totals every item`()``) for the test gutter ▶ and **Debug
    Test at Caret**; a breakpoint is marked in the first.

- `samples/debug/groovy/shelf.groovy` — the same shelf as a **Groovy** script and three class files (~110
  lines), for Editora's Groovy debugger (nothing to install beyond `groovy`). Open `shelf.groovy` and press F5:
  `groovy` compiles the class files beside it from source as the script needs them (Run and Debug run a file
  in its own folder; outside Editora, run `groovy shelf.groovy` in this folder). Every suggested spot is a
  `break here` comment. Plain breakpoints only: this debugger does not evaluate conditions, hit counts or log
  messages yet. `groovy shelf.groovy 3` checks out three items, a word is a caught error, and `crash` throws.
  - `samples/debug/groovy/shelf.groovy` — the script: a first plain breakpoint (the frame reads `shelf.run`),
    Step Into `checkout`, a **watch** on `total`, a `TreeMap` that grows, a breakpoint **inside a closure**
    (`shelf.checkout { closure }`), a caught `NumberFormatException`, and the `crash` argument for an
    **uncaught exception**.
  - `samples/debug/groovy/Item.groovy` — the `Item` record.
  - `samples/debug/groovy/Pricing.groovy` — discounts as maps, and `Pricing.apply`, which **recurses** through
    a stacked discount, so the call stack shows two `Pricing.apply` frames.
  - `samples/debug/groovy/Restock.groovy` — three named threads (`restock-1…3`) started with closures: the
    **Threads** view (frames read `Restock.run { closure }`), and a line that runs 480 times.
  - `samples/debug/groovy/spock/build.gradle` + `samples/debug/groovy/spock/settings.gradle` — an optional
    Gradle build that compiles the three class files above (not the script) and runs a **Spock** spec;
    `gradle test` in that folder fetches Groovy and Spock on first use.
  - `samples/debug/groovy/spock/src/test/groovy/ShelfSpec.groovy` — three green Spock features (one with a
    `where:` table): each `def "…"()` gets a gutter ▶, for **Run Test at Caret** and **Debug Test at Caret**;
    a breakpoint is marked in the first (to stop inside `Pricing.groovy`, give it a breakpoint too).

- `samples/debug/scala/project.scala` — the same shelf as a **Scala CLI** project (Scala 3, six files, ~140
  lines), for Editora's built-in debugger on Scala: nothing to install but Scala CLI (`scala-cli`, or `scala`
  3.5 and later, on `PATH`). Open the folder as a project, open `Main.scala` and press F5: Scala CLI compiles
  the whole folder (after asking to trust it; the first run downloads Scala 3.10.1) and runs it with the
  debugger's agent, which stops at your breakpoints. Every suggested spot is a `break here` comment.
  `scala-cli run .` runs it outside Editora, `scala-cli test .` runs the tests (both are in the Scala CLI
  toolbar button's popup). Plain breakpoints only: this debugger does not evaluate conditions, hit counts or
  log messages yet, so the spot where a hit count would go is marked as such. Breakpoints bind by file name,
  and stepping skips the Scala library.
  - `samples/debug/scala/project.scala` — the `//> using` directives for the whole folder: the Scala version
    and munit for the tests.
  - `samples/debug/scala/Main.scala` — the entry point (`@main def shelfDemo`): a first plain breakpoint,
    **Step Into / Step Out** on the top-level `greeting`, and the `crash` program argument for an **uncaught
    exception** (a `NoSuchElementException`, which stops the debugger where it is thrown; any other argument
    is parsed, a word is a *caught* one).
  - `samples/debug/scala/Shelf.scala` — the `Item` case class and the `checkout` loop: a **watch** on `total`,
    a `TreeMap` that grows, step-into on `Pricing.discountFor`, a breakpoint **inside a lambda** in a `filter`
    (its frame reads `Shelf { lambda }`), and `parseQuantity` with a caught `NumberFormatException` (`err` in
    Variables, or the **Caught Exceptions** filter).
  - `samples/debug/scala/Pricing.scala` — the `Discount` enum: an `if` arm hit once per big item, and `apply`,
    whose `Stacked` case **recurses**, so the call stack shows nested `Pricing.apply` frames.
  - `samples/debug/scala/Restock.scala` — three named worker threads (`restock-1…3`): the **Threads** view, and
    a line that runs 480 times (where a hit-count breakpoint would go).
  - `samples/debug/scala/Shelf.test.scala` — five green munit tests, run with `scala-cli test .` (munit comes
    from the `//> using test.dep`); their results print in the Output console, since a Scala test has no ▶
    of its own.

- `samples/debug/dart/pubspec.yaml` — the same shelf as a **Dart package** (seven files, ~185 lines), for
  debugging Dart on the SDK's own debugger (`dart debug_adapter`; put `dart` on your `PATH`). Open
  `bin/shelf_sample.dart` and press F5: the debugger stops at your breakpoints, with conditions and logpoints.
  Run File (the gutter ▶) runs it with `dart run`. Every suggested spot is a `break here` comment.
  `dart pub get` fetches `package:test`, the one dependency (dev only); `dart run` runs it outside Editora,
  `dart test` runs the tests, and the `crash` program argument throws a `TypeError` nobody catches, which
  stops the debugger where it was thrown.
  - `samples/debug/dart/bin/shelf_sample.dart` — the entry point: a first plain breakpoint, Step Into
    `checkout`, a caught `FormatException` for a word argument, and the `crash` argument.
  - `samples/debug/dart/lib/shelf_sample.dart` — the package's library, which exports `lib/src`.
  - `samples/debug/dart/lib/src/checkout.dart` — the `Item` class and the checkout loop: a **watch** on
    `total`, a **logpoint**, a **conditional** breakpoint in a `where` closure (`item.sku == 'C-2'`), a map
    that grows, and `parseQuantity` rethrowing a `FormatException` (**All Exceptions** in the Breakpoints
    list stops where it is thrown).
  - `samples/debug/dart/lib/src/pricing.dart` — a sealed `Discount` class and `apply`, whose pattern-matching
    `switch` **recurses** through a stacked discount, so the call stack shows two `apply` frames (a condition,
    `percent == 5`, stops in the inner one).
  - `samples/debug/dart/lib/src/restock.dart` — three isolates named `restock-1…3` (`Isolate.run`): the
    **Threads** view lists each beside `main`, and a breakpoint in their loop stops in each isolate (the
    line runs 480 times; a condition such as `n == 100` stops once per isolate).
  - `samples/debug/dart/test/shelf_test.dart` — five green `package:test` tests (two in a `group`): put the
    caret in one and use **Debug Test at Caret**; a breakpoint is marked in the first.

- `samples/debug/lua/shelf.lua` — the same shelf as a **Lua 5.4** script (three files with `require`, ~125
  lines), for debugging Lua on Local Lua Debugger (Settings → Debugging → Lua; Install there fetches it; it
  runs on Node.js). Open `shelf.lua` and press F5: it runs in its folder under the debugger, which stops at
  your breakpoints (conditions; locals, upvalues and globals in Variables; **Set Value**). Every suggested
  spot is a `break here` comment. `lua shelf.lua` runs it outside Editora. A word argument raises an
  error that `pcall` catches, but the debugger still stops where it was raised. The `crash` argument
  indexes `nil`, which nobody catches.
  - `samples/debug/lua/shelf.lua` — the items as tables and the checkout loop: a first plain breakpoint, a
    **watch** on `total` (or Set Value on it), a **conditional** breakpoint (`it.sku == "C-2"`), a table
    that grows, and `parse_quantity` raising an error.
  - `samples/debug/lua/pricing.lua` — `pricing.apply` **recurses** through a stacked discount, so the call
    stack shows two `apply` frames. Its parenthesised `return` keeps it a real call, not a tail call.
  - `samples/debug/lua/restock.lua` — Lua has no threads, so three coroutines take turns instead. Each one
    is a row of the **Threads** view (named `thread: 0x…`, beside `main thread`). A breakpoint in a
    coroutine stops in its own call stack, and the line runs 480 times
    (a condition, `n == 100 and name == "restock-2"`, stops in one).
  - `samples/debug/lua/.vscode/launch.json` — **Debug: Start Configuration…** with Local Lua Debugger's
    `lua-local` form: `lua` runs `shelf.lua` with a `pickString` argument (`6`, `3`, `word` or `crash`).

- `samples/debug/elixir/mix.exs` — the same shelf as a **Mix project** (eight files, ~200 lines, no
  dependencies), for debugging Elixir on ElixirLS (Settings → Debugging → Elixir; Install there fetches it).
  Open `shelf.exs` and press F5: after asking to trust the folder, ElixirLS runs `mix run shelf.exs` with
  the project's modules interpreted, so breakpoints in `lib/` stop with their variables. The first run
  compiles, and its output shows in the Debug console. Every suggested spot is a `break here` comment on
  the line above it, where `mix format` keeps comments. `mix run shelf.exs` runs it outside Editora,
  `mix test` runs the tests, and the `crash` argument raises a `KeyError` that ends the run, shown in
  the Debug console. Plain breakpoints only: the guide documents no conditions, hit counts or logpoints
  for Elixir, so the two spots where they would go are marked as such.
  - `samples/debug/elixir/shelf.exs` — the entry script: F5 or Run File (the gutter ▶) runs it with the
    project loaded, and its arguments reach `System.argv()`.
  - `samples/debug/elixir/lib/shelf.ex` — `main/1`: a first plain breakpoint, Step Into `checkout`, whose
    `Enum.reduce` carries `total` and `by_prefix` through every pass, a comprehension (where a condition
    would go), and `parse_quantity` raising an `ArgumentError` that `main` rescues.
  - `samples/debug/elixir/lib/shelf/item.ex` — the `Item` struct, shown in Variables with its fields.
  - `samples/debug/elixir/lib/shelf/pricing.ex` — discounts as tuples: `apply_discount/2` matches on their
    shape and **recurses** through a stacked one. The first part of a stack has the `:stacked` frame below
    it; the second part is a tail call, which replaces that frame.
  - `samples/debug/elixir/lib/shelf/restock.ex` — three `Task` processes call one `GenServer`: a stop in a
    task shows its `name`, and the counter's `handle_call` runs 480 times in its own process. The
    **Threads** view lists every process of the VM, the tasks among them as `Task.Supervised.reply/3`.
  - `samples/debug/elixir/test/shelf_test.exs` + `samples/debug/elixir/test/test_helper.exs` — five green
    ExUnit tests (two in a `describe`): put the caret in one and use **Debug Test at Caret**
    (`mix test file:line`); a breakpoint is marked in the first.

- `samples/debug/powershell/shelf.ps1` — the same shelf as a **PowerShell** script and module (~125 lines),
  for debugging PowerShell on PowerShell Editor Services (needs `pwsh` and PSES; see Settings → Debugging →
  PowerShell). Open `shelf.ps1` and press F5: the script runs on PSES, which stops at your breakpoints and
  writes its output to the Debug console. Every suggested spot is a `break here` comment. A logpoint's
  message is a PowerShell string (`$($item.Name) total = $total`). `pwsh shelf.ps1` runs it outside Editora,
  `pwsh shelf.ps1 3` totals three items, `pwsh shelf.ps1 many` reports a bad quantity, and
  `pwsh shelf.ps1 crash` ends on an error nobody catches. (It doesn't set `Set-StrictMode`: under it, PSES
  hit-count breakpoints never stop.)
  - `samples/debug/powershell/shelf.ps1` — a first plain breakpoint, **Set Value** on `$limit`, Step Into
    `Invoke-Checkout`, a **watch** on `$total`, a **logpoint**, an ordered hashtable that grows, a
    **conditional** breakpoint (`$item.Sku -eq 'C-2'`), a caught parse error (`$_` in Variables), and three
    workers' nested loop for a **hit-count** breakpoint on a line that runs 480 times.
  - `samples/debug/powershell/Pricing.psm1` — the module `shelf.ps1` imports: Step Into lands here, and
    `Invoke-Discount` **recurses** through a stacked discount, so the call stack shows two
    `Invoke-Discount` frames (a **function breakpoint** on `Invoke-Discount` stops on every call).
  - `samples/debug/powershell/.vscode/launch.json` — **Debug: Start Configuration…** with VS Code's
    `PowerShell` form: the script with a `pickString` argument, and a **command** instead of a file that
    imports the module and debugs `Invoke-Discount` alone.

## build-tools/ — Maven / Gradle / npm / Cargo / Go / sbt / Mill / Leiningen / Babashka toolbar button + actions popup + tests

Nine tiny, self-contained projects — one per build tool. Open a file under a project's folder and
its build-tool toolbar button appears (each button stays hidden until its marker file is detected);
click it for the sectioned actions popup. The projects are **standalone** — the repo's own build
never picks them up (the Maven sample isn't a `<module>` of the root pom, the Gradle sample has its
own `settings.gradle`), and every command is harmless (an `@echo`/`println`, or a lifecycle phase you
choose to run). Each needs its tool on `PATH` to actually run
(`mvn`/`gradle`/`npm`/`cargo`/`go`/`sbt`/`mill`/`lein`/`bb`); the button + popup show regardless.
(Build Tools are disabled in Simple UI mode and for remote files.) The Gradle **Kotlin DSL**
(`build.gradle.kts`) is covered by `samples/debug/kotlin/build.gradle.kts`.

Most of them have **tests**, for the Test Results tool window and the test gutter ▶. Each suite has one
passing test, one that **fails on purpose** and one that is **skipped on purpose**, so every status
has an example — a red result here is the sample working, not a regression. Each test file sits
beside the source it tests under a conventional name, so **Go: Related File** jumps between them.
sbt, Mill and Leiningen test output stays in the Output console instead: the Test Results window does
not read Scala or Clojure test output yet. For test frameworks rather than build tools, see `tests/`.

- `samples/build-tools/maven/pom.xml` + `samples/build-tools/maven/src/main/java/com/example/App.java`
  — the popup lists the Lifecycle phases (a Task each), the `release` **profile** (a checkable
  toggle → `-Prelease`), and the surefire `integration-tests` execution goal under Plugins. The
  `pom.xml` also has a **preview** (coordinates, properties, dependencies and plugins in aligned
  columns). `samples/build-tools/maven/src/test/java/com/example/AppTest.java` is a JUnit 5 class
  with a `@ParameterizedTest`, a `@DisplayName`, a `@Disabled` test and a `@Nested` class; `mvn test`
  downloads JUnit on first run.
- `samples/build-tools/gradle/build.gradle` + `samples/build-tools/gradle/settings.gradle` — the
  popup shows the static Common section (build/clean/test/assemble/check/jar/run/bootRun) plus
  **Load all tasks…** (runs `gradle tasks --all` to list the rest, including the custom `hello` task).
- `samples/build-tools/npm/package.json` + `samples/build-tools/npm/index.js` — the popup lists the
  `scripts` (`start`/`build`/`test`/`lint`, each `npm run <name>`) + a Common `install`/`ci`; the
  `packageManager` field would switch the runner (npm/yarn/pnpm/bun).
  `samples/build-tools/npm/index.test.js` uses Node's built-in test runner (no dependencies); the
  `test` script prints TAP.
- `samples/build-tools/cargo/Cargo.toml` + `samples/build-tools/cargo/src/main.rs` — the popup shows
  the standard subcommands, the explicit `cargo-demo` binary under Targets (`cargo run --bin
  cargo-demo`), and a `--release` toggle. The tests are a `#[cfg(test)]` module in `main.rs`.
- `samples/build-tools/go/go.mod` + `samples/build-tools/go/main.go` — the popup shows the standard
  `go` subcommands over the whole module (`build ./...`, `run .`, `test ./...`, `vet`, `fmt`, `mod
  tidy`, …); the `module example.com/go-demo` line is the Settings "Found: …" label.
  `samples/build-tools/go/main_test.go` holds the tests, including a table-driven one with subtests.

- `samples/build-tools/sbt/build.sbt` + `samples/build-tools/sbt/src/main/scala/demo/Main.scala` — the popup
  shows the static Common tasks (`compile`/`test`/`run`/`clean`/`package`/`Test/compile`/`update`/`doc`) plus
  **Load all tasks…**, which runs `sbt projects` and lists `compile`/`test`/`run` for the `root` and `core`
  subprojects (`core` is a library, so `core/run` reports no main class). The custom `hello` task is not
  listed: type `hello` into *Run custom…*. Run on `Main.scala` is `sbt "runMain demo.hello"`.
  `samples/build-tools/sbt/project/build.properties` pins sbt 1.13.1 (the `sbt` launcher fetches it, Scala
  3.10.1 and munit on first run). `samples/build-tools/sbt/core/src/main/scala/demo/Greeting.scala` is the
  `core` subproject, and `samples/build-tools/sbt/core/src/test/scala/demo/GreetingTest.scala` its munit
  tests (one passes, a table of two, one fails on purpose, one `.ignore`d on purpose); `sbt test` runs them
  through the root's aggregate, and their results stay in the Output console, not Test Results.
- `samples/build-tools/mill/build.mill` + `samples/build-tools/mill/app/src/demo/Main.scala` — the
  `//| mill-version: 1.4.0` header picks the Mill version and `mill-jvm-version: system` keeps Mill on the JDK
  Editora passes (no `./mill` launcher is shipped, so this needs `mill` on `PATH`). The popup shows
  `__.compile`/`__.test`/`clean`/`resolve _` plus **Load all tasks…** (`mill resolve __.compile`):
  `app.compile`, `app.run` and the test module `app.test`. Run on `Main.scala` is `mill app.runMain
  demo.hello`. `samples/build-tools/mill/app/test/src/demo/MainTest.scala` holds munit tests (pass, fail on
  purpose, skip on purpose); their results stay in the Output console.
- `samples/build-tools/lein/project.clj` + `samples/build-tools/lein/src/lein_demo/core.clj` — the popup shows
  the common `lein` tasks (`run`/`test`/`check`/`compile`/`jar`/`uberjar`/`install`/`deps`/`clean`); a
  `project.clj` is Clojure code, so its `greet` alias is not read: type `greet` into *Run custom…*
  (`lein greet` prints "Hello from Grace."). Run on `core.clj` is `lein run -m lein-demo.core`.
  `samples/build-tools/lein/test/lein_demo/core_test.clj` is clojure.test: one passing test, an `are` table,
  and one that fails on purpose; clojure.test has no skip, so there is no skipped one. `lein test` output
  stays in the Output console.
- `samples/build-tools/babashka/bb.edn` — the popup lists the `:tasks` in file order (`hello`, `banner`,
  `countdown`, each `bb run <task>`) plus `bb tasks`; the private `-stamp` task is left out, as `bb tasks`
  leaves it out, and `banner` `:depends` on it. Every task only prints. `samples/build-tools/babashka/countdown.bb`
  is a script: Run (gutter ▶) is `bb countdown.bb`, the `countdown` task runs it with 5, and Debug says
  Babashka can't be debugged.

## spring-boot/ — Spring Boot configuration files (Spring Boot server)

A small Spring Boot 3.5 web app (Maven, starter-web + actuator). Its configuration files go to the Spring Boot
language server (Settings → Languages → Spring Boot; the first one opened offers to install it, about 98 MB). The
project needs its dependencies in `~/.m2`: build it once (`mvn -f samples/spring-boot/pom.xml compile`), or let
the server resolve them on its first start.

- `samples/spring-boot/src/main/resources/application.properties` — type `server.` for key completion; hover a key
  for its type, default and description. It is valid, so the app runs.
- `samples/spring-boot/src/main/resources/application-broken.properties` — the checks, in a profile that is never
  active (active, the app would exit at startup). Three lines are reported: an unknown key
  (`server.greeting-banner`), a value of the wrong type (`server.port=eighty`) and the duplicate `server.port`.
- `samples/spring-boot/src/main/resources/application-dev.yml` — the same in YAML, for the `dev` profile:
  `spring.application.title` is reported as unknown.
- `samples/spring-boot/pom.xml` + `samples/spring-boot/src/main/java/com/example/greeting/GreetingApplication.java`
  — the project the server models (a controller, a service with a `@Value` property). Run it from the gutter ▶ or
  with *Debug via Build Tool* (`spring-boot:run`).

## tests/ — test frameworks (Test Results, gutter ▶, Run/Debug Test at Caret)

One tiny, **standalone** project per test framework, each testing a small piece of the shelf logic
the `debug/` projects share (an item's subtotal, a percentage off, a quantity read from text). Open its
test file: each test has a ▶ in the gutter, **Run File** runs the whole file, **Run Test at Caret** and
**Debug Test at Caret** take the test the caret is in, and the results fill the Test Results tool
window. Like the `build-tools/` suites, each has one passing test, one that **fails on purpose** and
one that is **skipped on purpose** (plus a parameterized or table-driven one where the framework has
it), each commented as such, so every Test Results status has an example — a red result here is the
sample working, not a regression. Each project needs its language and, unless it ships with the
language, its test framework, which the project's own build tool fetches; the repo's build never picks
them up.

- `samples/tests/pytest/pyproject.toml` + `samples/tests/pytest/cart.py` — a **pytest** project: the
  `pyproject.toml` is the project marker (**Run Tests** runs every test from here) and holds pytest's
  settings (`-ra`) and a `test` dependency group. pytest must be installed for the Python Editora uses, for
  example `python3 -m venv .venv && .venv/bin/pip install pytest` in this folder. Without pytest these tests
  don't run: they aren't `unittest` tests. `samples/tests/pytest/test_cart.py` has a passing test, one
  that fails on purpose, a `@pytest.mark.skip` one, and a `TestLineTotal` class with a
  `@pytest.mark.parametrize` test (three cases, one row each); `samples/tests/pytest/conftest.py` holds the
  `cart` fixture the first two take.
- `samples/tests/jest/package.json` + `samples/tests/jest/shelf.js` — a **Jest** project. The `jest`
  devDependency is what makes Editora run Jest once `npm install` has put it in `node_modules`; before that,
  the test file runs under `node --test`. `samples/tests/jest/shelf.test.js` has a passing test, one that
  **fails on purpose**, one **skipped on purpose** (`test.skip`), a three-row `test.each` table, and one test
  outside the `describe` block. Run Test at Caret passes the test's name with `-t`.
- `samples/tests/vitest/package.json` + `samples/tests/vitest/shelf.js` — the same for **Vitest**: the
  `vitest` devDependency picks Vitest (run once, as `vitest run`), and the package is an ES module
  (`"type": "module"`). `samples/tests/vitest/shelf.test.js` imports `describe`/`test`/`expect` from `vitest`
  and has the same pass, fail and skip tests, plus a `test.each` over objects with `$price`-style titles.
- `samples/tests/googletest/shelf_test.cpp` — GoogleTest: `TEST`s (one `GTEST_SKIP()`) and a `TEST_P`
  instantiated with three percentages (`Percents/DiscountTest.StaysInRange/0`…`/2`), testing
  `samples/tests/googletest/shelf.hpp`. `samples/tests/googletest/CMakeLists.txt` downloads GoogleTest
  1.17.0 with `FetchContent` on the first configure (needs the network once); Editora configures a Debug
  build in `build/editora-debug` and runs the program with `--gtest_filter`. Needs `cmake` and a C++17
  compiler.
- `samples/tests/catch2/shelf_test.cpp` — Catch2 3: `TEST_CASE`s with `SECTION`s, a `SKIP()`, and a
  `GENERATE` table, testing `samples/tests/catch2/shelf.hpp`. `samples/tests/catch2/CMakeLists.txt`
  downloads Catch2 3.8.1 the same way; one test runs by its name as a test spec.
- `samples/tests/doctest/shelf_test.cpp` — doctest: `TEST_CASE`s with `SUBCASE`s, one decorated
  `* doctest::skip()`, and a `TEST_CASE_TEMPLATE` over `int` and `double`, testing
  `samples/tests/doctest/shelf.hpp`. `samples/tests/doctest/CMakeLists.txt` downloads doctest 2.4.12
  (its own CMakeLists asks for CMake 3.5, so configuring prints a harmless deprecation warning); one
  test runs with `--test-case`.
- `samples/tests/rspec/spec/shelf_spec.rb` — RSpec: examples that pass, fail on purpose, `skip` and are
  `pending`, an `each` table and `it_behaves_like` shared examples, testing
  `samples/tests/rspec/lib/shelf.rb`. No Gemfile: it runs as `rspec spec/shelf_spec.rb` (`:LINE` for the
  example or group at the caret) with the `rspec` gem installed.
- `samples/tests/minitest/test/shelf_test.rb` — Minitest (ships with Ruby): `def test_…` methods, one
  `skip` and one table test, testing `samples/tests/minitest/lib/shelf.rb`; it runs as
  `ruby -Itest test/shelf_test.rb` (`-n test_name` for the test at the caret).
- `samples/tests/phpunit/tests/ShelfTest.php` — PHPUnit 11: `test…` methods, one marked `#[Test]`, a
  `markTestSkipped` and a `#[DataProvider]` with three named rows, testing
  `samples/tests/phpunit/src/Item.php` and `samples/tests/phpunit/src/Pricing.php`.
  `samples/tests/phpunit/composer.json` declares PHPUnit as `require-dev` (`composer install` fetches
  it into `vendor/`; without that, the `phpunit` on the PATH runs it) and
  `samples/tests/phpunit/phpunit.xml` is its configuration, which Editora runs the tests beside.
- `samples/tests/exunit/mix.exs` + `samples/tests/exunit/lib/calc.ex` — an **ExUnit** suite in a Mix project
  of its own, so its failure on purpose never reaches the green tests of `samples/debug/elixir/`. Run File
  on `samples/tests/exunit/test/calc_test.exs` runs `mix test --trace` on it, and Test Results fills test
  by test. It has one passing test, one that **fails on purpose**, one **skipped on purpose**
  (`@tag :skip`), and a table of three `divide` tests made by a `for` inside a `describe` (ExUnit has no
  parameterized tests). **Run Test at Caret** runs only the test or `describe` at the caret. No
  dependencies; `samples/tests/exunit/test/test_helper.exs` starts ExUnit.
- `samples/tests/testcontainers/pom.xml` + `samples/tests/testcontainers/src/main/java/com/example/shelf/Shelf.java`
  — a Maven project whose JUnit 5 tests run against a **real PostgreSQL** that **Testcontainers** starts in a
  container (`postgres:17-alpine`). It needs Docker or Podman running (the user guide's *Test runner →
  Testcontainers* section covers Podman and a desktop-launched Editora); the first run pulls the image,
  which the Output console shows. Without Docker the whole class is **skipped**, not failed
  (`@Testcontainers(disabledWithoutDocker = true)`).
  `samples/tests/testcontainers/src/test/java/com/example/shelf/ShelfTest.java` shares one static container
  across the class and has two passing tests (one proves a `CHECK` constraint that only a real database
  enforces), one that **fails on purpose** (`0` against `0.00`), one **skipped on purpose** (`@Disabled`) and
  a three-row `@CsvSource` parameterized test. Its gutter ▶, Run Test at Caret and Test Results work as for
  any Maven test.

## images/ — image viewer

- `samples/images/sample.png` — opens in the read-only image viewer (zoom out/in/fit/actual, Ctrl+wheel)
  instead of the hex viewer. It has an alpha channel.
- `samples/images/sample.jpg`, `samples/images/sample.gif` (two frames), `samples/images/sample.bmp`
  (60 × 40, to test zooming in on a small image) — the other raster formats the viewer accepts.

## http/ — HTTP client

Every request goes to a public echo service (httpbin.org, plus jsonplaceholder.typicode.com in
`requests.http`), so these samples need a network connection; the few that go elsewhere fail on purpose and
say so. Pick the **dev** environment in the response view first. Scripts (`handlers.http`,
`pre-request.http`, `debug.http`) need Node.js and ask to trust the folder; `dynamic-variables.http` asks
before reading `$env` / `$dotenv`. **Run All** (`http.runFile`) runs a file in order, which chaining,
captures, session variables and cookies need. Values that look like secrets are fake.

- `samples/http/requests.http` — the basics: run the per-request ▶; uses `{{title}}`/`{{token}}` from the
  environment files.
- `samples/http/request-line.http` — the request line and format: a lower-case and a custom method, a URL
  without a scheme, a path with a `Host` header, a query continued on `?`/`&` lines, `HTTP/1.1` / `HTTP/2`,
  a continued header, non-ASCII and emoji in the URL, `@no-auto-encoding`, comment lines in a body, `\{{`
  for a literal `{{`, and the unsupported `GRAPHQL` / `WEBSOCKET` / `GRPC` (not sent).
- `samples/http/directives.http` — cookies shared by Run All and `@no-cookie-jar`, `@no-redirect`,
  `@no-log`, a `// @name`, `@timeout` (times out on purpose) and `@connection-timeout` (an unreachable
  address, on purpose).
- `samples/http/advanced.rest` — the `.rest` extension, in-file `@variables`, a **named request** and one
  **chained** to it (`{{create.response.body.$.json.item}}`), a request named by its `### Fetch` title and
  chained to a response header, dynamic variables, **Basic** and **Digest** auth shorthand, an **external
  body** (`< ./body.json`, from `samples/http/body.json`), a **multipart** form, `@no-redirect` /
  `@timeout`, and a request with no method.
- `samples/http/environments.http` — values from `samples/http/http-client.env.json` (`dev`/`prod`, a
  `$shared` section, nested objects `{{api.version}}`, arrays `{{users[0].name}}`, a value built from other
  values) and `samples/http/http-client.private.env.json` (wins over the public file, holds the signing
  key, defines a private-only `local` environment, and has comments and trailing commas); a later `@who`
  line taking over; and a typo (`{{tittle}}`) that is underlined and sent empty with a warning.
- `samples/http/dynamic-variables.http` — every dynamic variable: `$uuid`, `$randomInt` (with a range),
  `$random.*`, `$timestamp`, `$isoTimestamp`, `$datetime` / `$localDatetime` with `iso8601`, `rfc1123`,
  Day.js and Java patterns and offsets; and `$env`, `$processEnv` and `$dotenv`, reading
  `samples/http/.env` (fake keys).
- `samples/http/bodies.http` — `< file` sent as is vs `<@ file` filled in (`samples/http/bodies/template.json`),
  `<@latin1` (`samples/http/bodies/latin1.txt`, ISO-8859-1 bytes), a body path with a variable
  (`samples/http/bodies/small.json`), an inline body in the `Content-Type` charset, a URL-encoded form,
  and multipart with variables in part headers and paths and a `<@` part.
- `samples/http/save-response.http` — `>>` (never overwrites: `uuid.json`, then `uuid-1.json`), `>>!`
  (replaces), a path with a variable, and an error status that leaves the file alone. Writes to
  `samples/http/responses/`, which is git-ignored.
- `samples/http/checks.http` — `# @assert` with every subject (`status`, `time`, `header`, `body`,
  JSONPath with indexes and `["a b"]`) and operator (`==` … `>=`, `contains`, `matches`, `exists`,
  `!exists`); `# @capture` of a JSONPath value, a header, the status, the body, and one that finds
  nothing (a warning); a request using the captures; and one that fails on purpose, where Run All ends.
- `samples/http/handlers.http` — JavaScript response handlers: `client.test` / `assert` / `log`,
  `console.log`, `jsonPath`, the `response` object (body, status, headers, content type, cookies), the
  `request` object (`tryGetSubstituted()` / `getRaw()`), `client.global` (set, get, isEmpty, clear,
  clearAll) winning over the environment, `client.global.headers`, an `async` test that calls `fetch`,
  `client.exit()`, and an error reported with its line. One handler is a file:
  `samples/http/scripts/check-auth.js`.
- `samples/http/pre-request.http` — pre-request scripts: `request.variables.set`, an HMAC and a JWT
  (`jwt.sign` / `verify` / `decode`) with the private file's signing key, every hash and HMAC input and
  output form (checked against known values), a script file (`samples/http/scripts/request-id.js`) setting
  a global header, a request's own header winning over it, `client.exit()` still sending, and a failing
  script whose request is not sent.
- `samples/http/debug.http` — **HTTP: Debug Request at Caret**: breakpoints on the lines of a `{% %}`
  pre-request script and handler, and in `samples/http/scripts/check-auth.js`. Needs JavaScript debugging
  on and vscode-js-debug installed.
- `samples/http/responses.http` — what the response view does with JSON, XML, HTML (long lines for
  **Wrap**), an image, other binary bodies, gzip and deflate, a redirect (where it ended), a redirect to
  another host that carried a custom header (a warning), error statuses, and a refused connection and an
  unknown host (errors as sentences).
- `samples/http/curl-commands.txt` — commands to copy for **Import cURL**: a browser's "Copy as cURL" with
  a `{{` in its body, Windows `curl.exe` with `^`, a `$ curl` README line with `--digest`, a `-F` form with
  a file, and a body with `###` and `>` lines that become comments.

## log/ — log viewer

- `samples/log/levels.log` — every level TRACE→FATAL; test the level filter + per-level coloring.
- `samples/log/stacktraces.log` — Java/Python/Node frames; double-click a frame to jump (clickable
  stack traces).
- `samples/log/app.log.1` — a **rotated** name (recognised without a `.log` extension), in Logback
  layout, with **multi-line records**: a wrapped warning and an exception with a `Caused by:` chain.
  Set the level floor to WARN, or filter for `pool`, and check each record stays whole and keeps its
  real line numbers. One TRACE line has the word "error" in its message and must stay TRACE.
- `samples/log/json.log` — **structured** logs, one JSON object per line: string levels with the keys
  in any order, pino's numeric levels (30/40/50/60), and a `severity` field.
- `samples/log/kubernetes.log` — **klog**: the level is the first letter (`I`/`W`/`E`/`F`).
- `samples/log/syslog` — an **extensionless** name; only the lines whose message carries a level
  prefix (`error:`, `warning:`) are colored, the rest stay neutral.
- `samples/log/access_log` — an Apache/nginx **access log**: the level comes from the status code
  (2xx/3xx info, 4xx warning, 5xx error).
- `samples/log/server.out` — recognised by **content**, not by name: .NET console logging (`info:`,
  `warn:`, `fail:`, `crit:`, each with an indented continuation line), nginx's error log (`[error]`),
  and `java.util.logging` (`SEVERE:` on the line after the timestamp).

To exercise **Follow**, append to a scratch file under the git-ignored `samples/perf/` folder and open it:

```sh
mkdir -p samples/perf && while true; do echo "$(date '+%F %T') INFO tick" >> samples/perf/follow.log; sleep 1; done
```

## diff/ — diff viewer + merge

- `samples/diff/original.txt` + `samples/diff/modified.txt` — Compare With… to see a side-by-side
  diff.
- `samples/diff/inventory-before.py` + `samples/diff/inventory-after.py` — a realistic pair for
  Compare With…: a **moved** function, a rewritten one, a **word-level** change inside a line
  (`%s` → `%.1f`, `64` → `128`), an **indentation-only** change (try the ignore-whitespace toggle),
  an added import and an added parameter. Good for next/previous-change navigation and patch export.
- `samples/diff/conflict.txt` — Git merge-conflict markers; opens in the merge resolver.
- `samples/diff/conflict-diff3.txt` — two conflicts in the **diff3** style: each carries the common
  ancestor between `|||||||` and `=======`, with unconflicted text between and after them.

## encodings/ — charset + EOL detection

Bytes are preserved verbatim via `.gitattributes` (`-text`), so don't "fix" them.

- `samples/encodings/utf8-bom.txt` — UTF-8 with a BOM.
- `samples/encodings/utf16le.txt` — UTF-16 LE (no BOM).
- `samples/encodings/utf16be.txt` — UTF-16 BE, with a BOM.
- `samples/encodings/latin1.txt` — ISO-8859-1.
- `samples/encodings/crlf.txt` — CRLF line endings (status bar should show `CRLF`).
- `samples/encodings/shift-jis.txt` — Japanese in Shift_JIS. Detection cannot know it: it opens through a
  lossless stand-in (status bar encoding in the warning colour). Click the encoding → Reopen with Encoding →
  `Shift_JIS` shows the Japanese text; the choice is remembered for the file.
- `samples/encodings/windows-1251.txt` — Russian in windows-1251 (opens as Windows-1252 mojibake until
  reopened as `windows-1251`).
- `samples/encodings/gbk.txt` — Chinese in GBK (reopen as `GBK`). Save with Encoding → UTF-8, then save,
  converts it.

## encrypted/ — encrypted files (GnuPG)

Needs GnuPG (`gpg`) installed; Doctor shows whether it is found. Every encrypted sample opens with the
passphrase **editora** (passphrase-only files, so no key is needed).

- `samples/encrypted/diary.md.asc` — ASCII-armored, Markdown inside: opens as Markdown after the passphrase
  prompt. Edit and save: it stays encrypted, and the save does not ask again. Click the status bar's
  *Encrypted · Passphrase* for the details card; Tools ▸ Encryption ▸ Lock File puts the text away.
- `samples/encrypted/release-notes.md.gpg` — the same as a binary `.gpg` file. Save As to `release-notes.md`
  asks before writing it unencrypted.
- `samples/encrypted/armored-message.md` — a note with an encrypted message pasted into it: put the caret in
  the block and run Encryption: Decrypt Block at Caret.
- `samples/encrypted/clear-signed.txt` — a clear-signed text. Encryption: Verify Signature says the signing
  key is unknown until `samples/encrypted/sample-public-key.asc` is imported (open it: the banner offers
  Import Key), then says the signature is good.

To try encrypting for people, open any plain file and run Encryption: Encrypt File… — the recipient picker
lists your own keyring.

## refactor-bench/ — what Editora's refactoring tools save an agent

- `samples/refactor-bench/pom.xml` — a standalone **Java 21 Maven** order library (not a `<module>` of the
  root pom) that `RefactorBenchProbeFxTest` copies for every run of the agents' refactoring benchmark
  ([docs/mcp-refactor-tools.md](../docs/mcp-refactor-tools.md), R8). Its names repeat on purpose, so that a
  text search finds more than the code means: two `rateFor` methods, two `Discount` interfaces, two `Money`
  classes and a second `cents()`. Open it as a project to try Rename Symbol, Call Hierarchy, Go to
  Implementation or the quick fix for a missing import by hand; `mvn -q test` runs its eight tests.
  - `samples/refactor-bench/src/main/java/com/example/orders/money/Money.java` — the amount in cents, whose `cents()` is used in most files (the rename task);
    `samples/refactor-bench/src/main/java/com/example/orders/legacy/Money.java` is the old one, a wrong import for the missing-import task.
  - `samples/refactor-bench/src/main/java/com/example/orders/tax/Region.java`, `samples/refactor-bench/src/main/java/com/example/orders/tax/TaxTable.java` — `TaxTable.rateFor`, called from four classes, one
    through a static import (the callers task); `samples/refactor-bench/src/main/java/com/example/orders/ship/ShippingTable.java` has a `rateFor` of its own,
    used by `samples/refactor-bench/src/main/java/com/example/orders/ship/Shipping.java`, and `samples/refactor-bench/src/main/java/com/example/orders/ship/Parcel.java` a `cents()` of its own.
  - `samples/refactor-bench/src/main/java/com/example/orders/discount/Discount.java` and its implementations `samples/refactor-bench/src/main/java/com/example/orders/discount/PercentOff.java`,
    `samples/refactor-bench/src/main/java/com/example/orders/discount/FixedOff.java`, `samples/refactor-bench/src/main/java/com/example/orders/discount/NoDiscount.java`, `samples/refactor-bench/src/main/java/com/example/orders/discount/TieredDiscount.java`
    (through its superclass) and `samples/refactor-bench/src/main/java/com/example/orders/loyalty/LoyaltyDiscount.java` (the implementations task);
    `samples/refactor-bench/src/main/java/com/example/orders/promo/Discount.java` and `samples/refactor-bench/src/main/java/com/example/orders/promo/BannerDiscount.java` are another interface of that name.
  - `samples/refactor-bench/src/main/java/com/example/orders/order/Line.java`, `samples/refactor-bench/src/main/java/com/example/orders/order/Order.java`, `samples/refactor-bench/src/main/java/com/example/orders/billing/Invoice.java` (its `Money` import is
    the one the missing-import task removes), `samples/refactor-bench/src/main/java/com/example/orders/billing/Receipt.java` (names `TaxTable.rateFor` in a
    comment only), `samples/refactor-bench/src/main/java/com/example/orders/quote/Quote.java`, `samples/refactor-bench/src/main/java/com/example/orders/report/TaxReport.java`.
  - `samples/refactor-bench/src/test/java/com/example/orders/order/OrderTest.java`, `samples/refactor-bench/src/test/java/com/example/orders/billing/InvoiceTest.java`, `samples/refactor-bench/src/test/java/com/example/orders/discount/DiscountTest.java` —
    green JUnit 5 tests; a task passes only when they still do.

## perf/ — large files (generated, not committed)

Run `java scripts/GenSamples.java` (a JDK 25 compact source file — run it from the repo root) to create
`samples/perf/` (git-ignored): a file just over the 200,000-line large-file cutoff and one over the 50 MB
read-only/capped-load cutoff. They are generated rather than committed so they never bloat git history.
Pass an MB count to scale the huge file, e.g. `java scripts/GenSamples.java 120`.

## Conventions for this corpus

- **Inert by name.** Config-like samples are named so they can't act on the repo (e.g. there's no
  real `.gitignore` here; the EditorConfig fixture is sandboxed with `root = true`).
- **No real secrets.** `.http` samples use obviously-fake tokens.
- **Keep it small.** A fixture is as long as its feature needs and no longer: most are a few lines,
  the syntax samples are 40–80, and `navigation/Warehouse.java` is long because length is its point.
  Large/perf inputs are generated, not committed.
- **Valid unless broken on purpose.** A sample should compile, parse or render cleanly, so the only
  squiggles a language server draws are the ones the sample is about. Deliberately broken files say
  so in a comment and in this README. Samples are self-contained: no imports that need a package
  install to resolve. The exceptions declare what they need in their own manifest, which
  their build tool fetches (a test framework under `tests/`, JUnit, `package:test`, munit), and say so here.
- **Prefer offline.** Use local images and files where a feature allows it. The HTTP samples and the
  Markdown badge are the exceptions, and are marked.
- **Update this README** when you add or remove a sample — `SamplesCorpusTest` fails otherwise.
