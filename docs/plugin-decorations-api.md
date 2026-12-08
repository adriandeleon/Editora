# Plugin decorations — plugin API level 2, 2026-12-06

Goal: a Java plugin can colour text and decorate any file from its own code, the way Editora's own features
do: token colours, background washes, problem underlines, inline notes and gutter marks. Today it can't. The
plugin API (level 1) reads and replaces text and nothing else. The only way to decorate is to ship a whole
language server (since #2068), and that works only for a language the plugin owns. A TODO highlighter, a
colour preview in CSS, coverage from a custom tool or a "this line changed upstream" mark can't be written.

**Status (2026-12-06): built**, with all six decisions taken as recommended (see the end). The reference for
plugin authors is [plugins.md → Decorators](plugins.md#decorators-plugin-api-level-2); this page keeps the design
and the reasons. Where the build differs from the first draft:

- `Tint` is `ACCENT`, `INFO`, `SUCCESS`, `WARNING`, `ERROR`, `MUTED`: the colours `OverlayPalette` already resolves
  for every theme. The git colours (`ADDED`, `MODIFIED`, `REMOVED`) were left out, so a plugin's mark never reads as
  a change bar.
- `GutterIcon.INFO` became `DIAMOND`: a filled shape reads at gutter size, an "i" did not.
- A pass runs 400 ms after the last edit, on its own pause per buffer, not on a `SettledEditDispatcher` milestone:
  the dispatcher is the editor's, and the runtime lives in `ui` (`PluginDecorations`).
- Problems live in the buffer's `PluginMarkup` beside the washes, notes and marks, so they follow edits the same
  way, and join the language server's in `LspCoordinator` (after ESLint's).
- Untitled and narrowed buffers are not asked, besides large files.

## What the editor already has

Each kind of decoration has a path in the editor already, built for a built-in feature. The API should feed
these paths, not add new drawing code.

| Kind | Built-in user | Path | How it draws |
|---|---|---|---|
| Token colours | LSP semantic tokens | `SemanticToken(line, startChar, length, cssClasses)` laid over the TextMate spans in `HighlightPass`, off the FX thread | Style spans: changes the text colour, themed by `.sem-*` classes |
| Background washes | Find matches, occurrences, TODOs | `SearchHighlightOverlay`, `OccurrenceHighlightOverlay`, `TodoHighlightOverlay`: canvas overlays in `OverlayLayer` | Behind the text, visible lines only, one redraw per pulse |
| Problems | LSP diagnostics | `LspDiagnostic` → `LspDiagnosticOverlay` (squiggles), `DiagnosticStripe` (scrollbar), hover, `ProblemsPanel` (fed by `LspCoordinator`) | Squiggle + stripe + Problems row |
| Inline notes | Inlay hints, code lenses, review markers | `BufferInlays`: one inlay factory per view reads the current maps | Inline nodes that are not text |
| Gutter marks | Bookmarks, breakpoints, git bars, blame | `BufferGutter`, cells built by `FoldManager` | Gutter cells |

Every one of these already handles split views (overlay followers, the inlay factory on both views), large
files, theme switches and edits.

## Design in one paragraph

A plugin registers a **decorator**. Editora asks it for decorations; the plugin doesn't push them. Editora calls
`decorate` off the FX thread with a snapshot of the file (path, language, text, version) after the file opens
and after edits settle. The plugin returns plain records: positions plus a **theme role**, never a colour or
JavaFX node. Editora drops the answer if the text changed meanwhile, maps each record onto the paths above and
draws it. The plugin can ask for a fresh pass when its own data changes, for example a new coverage file.
Clicks on a gutter mark or an inline note come back to the decorator on the FX thread.

Why pull and not push (`activeEditor().addHighlight(...)`):

- **Stale positions are Editora's problem, not the plugin's.** A pushed highlight goes wrong on the first
  keystroke unless every plugin tracks edits itself. With pull, Editora knows which text version an answer is
  for, keeps the old decorations shifted with the text (as semantic tokens are now) and asks again.
- **No buffer events needed.** "No buffer events" is a listed limitation of the API. Pull sidesteps it: the
  plugin never has to know a file opened, changed, was renamed or moved to a split.
- **The FX thread stays free.** The plugin's work runs on Editora's pool with a time budget. A slow or broken
  decorator costs that plugin's decorations, not typing speed.
- **One code path for every window, tab and split.** A per-window context already exists; the decorator is
  asked about the buffers of its own window.

## The API

All new types go in `com.editora.plugin`, name nothing of Editora beyond the API (`PluginApiJarTest`) and use no
JavaFX, so a decorator can be unit-tested without a toolkit. `PluginApi.VERSION` goes to 2, and the new members
are listed at level 2 in `plugin-api.txt` (`PluginApiCompatibilityTest`). Nothing at level 1 changes, so every
published plugin keeps loading.

### Registering

```java
public interface PluginContext {
    // ... level 1 unchanged ...

    /**
     * Level 2. Registers a decorator for this window's files. It is asked about each file it says it
     * applies to, when the file opens and after edits settle; its answer is drawn until the next one.
     * The handle asks for a fresh pass (new data of the plugin's own) or removes the decorator.
     */
    DecoratorHandle registerDecorator(String id, Decorator decorator);
}

public interface DecoratorHandle {
    /** Asks again for every file the decorator applies to (or one file). Any thread. */
    void refresh();
    void refresh(Path file);
    /** Removes the decorator and everything it drew. Any thread. */
    void remove();
}
```

`id` is namespaced `plugin.<pluginId>.<id>` like commands. It names the decorator in the Message Log, in the
Problems panel's source column and in a later Settings switch ("Decorations from this plugin").

### The decorator (implemented by the plugin)

```java
public interface Decorator {
    /** FX thread, cheap: whether to decorate this file at all. Default: every file. */
    default boolean appliesTo(DocumentInfo doc) { return true; }

    /** Off the FX thread. The decorations of {@code doc}, from scratch. */
    Decorations decorate(DocumentSnapshot doc);

    /** FX thread: a gutter mark or inline note with a {@code key} was clicked. Default: nothing. */
    default void clicked(DocumentInfo doc, String key, int line) {}
}

public interface DocumentInfo {
    Path path();              // may be on a remote (SSH) file system; null-free (untitled buffers are skipped)
    String languageId();      // Editora's id, e.g. "java", "css", "plaintext", or a plugin language's id
}

public interface DocumentSnapshot extends DocumentInfo {
    String text();            // the whole text at this version, \n line ends
    int lineCount();
    String line(int line);    // 0-based, without its \n
    long version();
    /** True once the text has moved on and this answer will be dropped: return early. */
    boolean cancelled();
}
```

`Decorator` is implemented by plugins, so like `Plugin` it may only gain `default` methods later.

### What a decorator returns

Positions are 0-based line and column, the column in UTF-16 units (a Java `String` index), as LSP uses and as
Editora's own records do. A range is `[start, end)` and may span lines.

```java
public record Range(int startLine, int startCol, int endLine, int endCol) {}

public record Decorations(
        List<TokenStyle> tokens,     // text colour
        List<Highlight> highlights,  // background wash
        List<Problem> problems,      // squiggle + stripe + Problems row + hover
        List<InlineNote> notes,      // inline, not text
        List<GutterMark> gutter) {   // in the gutter

    public static Decorations none() { ... }
    public static Builder builder() { ... }
}

/** Colours the text in the theme's colour for {@code role}. */
public record TokenStyle(Range range, TokenRole role, boolean bold, boolean italic) {}

/** Washes the background behind the range. */
public record Highlight(Range range, Tint tint) {}

/** A problem: squiggled, on the scrollbar, in the Problems panel, said on hover. */
public record Problem(Range range, Severity severity, String message, @Nullable String code, @Nullable String url) {}

/** Text drawn inline after {@code col} (or after the line's end, {@code col} = -1). */
public record InlineNote(int line, int col, String text, @Nullable String tooltip, Tint tint, @Nullable String key) {}

/** A mark in the gutter beside {@code line}. */
public record GutterMark(int line, GutterIcon icon, Tint tint, @Nullable String tooltip, @Nullable String key) {}
```

**Theme roles, not colours.** Every theme (Caret & Ink and the rest, light and dark) already colours these. A
plugin that names a hex colour would be wrong in one of the two modes. The roles are what the themes define:

- `TokenRole`: `KEYWORD`, `STRING`, `COMMENT`, `NUMBER`, `CONSTANT`, `TYPE`, `FUNCTION`, `VARIABLE`, `PARAMETER`,
  `PROPERTY`, `OPERATOR`, `TAG`, `ATTRIBUTE`, `ANNOTATION`, `ESCAPE`, `REGEXP`, `HEADING`, `DEPRECATED`. These are
  the TextMate classes plus the `.sem-*` ones in the themes now.
- `Tint`: `ACCENT`, `INFO`, `SUCCESS`, `WARNING`, `ERROR`, `MUTED`: the accent and status colours the themes
  already define.
- `Severity`: `ERROR`, `WARNING`, `INFO`, `HINT`, as `LspDiagnostic.Severity`.
- `GutterIcon`: `DOT`, `BAR`, `ARROW`, `CHECK`, `CROSS`, `FLAG`, `STAR`, `DIAMOND`. A fixed set of shapes drawn in
  the tint, so the gutter's width and look stay Editora's.

### An example

A TODO-age decorator that greys out TODOs older than a year, using `git blame` data the plugin has cached:

```java
public final class OldTodos implements Plugin {
    @Override
    public void start(PluginContext ctx) {
        DecoratorHandle h = ctx.registerDecorator("old-todos", new Decorator() {
            @Override
            public Decorations decorate(DocumentSnapshot doc) {
                var b = Decorations.builder();
                for (int i = 0; i < doc.lineCount() && !doc.cancelled(); i++) {
                    int at = doc.line(i).indexOf("TODO");
                    if (at >= 0 && blame.isOlderThanAYear(doc.path(), i)) {
                        b.highlight(new Range(i, at, i, doc.line(i).length()), Tint.MUTED);
                        b.gutter(new GutterMark(i, GutterIcon.FLAG, Tint.WARNING, "TODO older than a year", "todo:" + i));
                    }
                }
                return b.build();
            }

            @Override
            public void clicked(DocumentInfo doc, String key, int line) {
                ctx.setStatus("Blame for line " + (line + 1) + " …");
            }
        });
        blame.onRefreshed(h::refresh); // new blame data → ask again
    }
}
```

## How Editora runs it

**When.** A pass runs when a file the decorator applies to opens or becomes visible, 400 ms after the last edit,
and on `refresh()`. Only visible buffers are decorated; a background tab is
decorated when it is shown.

**Where.** On a pool of two threads shared by all windows, at most one pass per decorator per buffer at a time. A new pass
for the same buffer cancels the old one (`cancelled()` turns true) and starts once the old one has returned. A pass
still running after `HUNG_PASS_MS` (10 s) is named in the status line; its decorator is not asked again, in any
window, until it returns, and the pool takes one more thread meanwhile so the other decorators keep running. The
plugin's class loader is the thread's context loader, as in `start`.

**Stale answers.** The answer is applied only if the buffer is still at `version`. Between an edit and the next
answer, the old decorations stay and follow the text, as semantic tokens and inlay hints do. On the edited lines
themselves they're hidden, so nothing is drawn on shifted text.

**Budget and failures.**

- A pass that takes more than 2 s is noted in the Message Log once per decorator.
- A pass that throws is reported with the plugin's name, like a failing command. After 3 failures in a row the
  decorator is paused for that buffer until the next edit.
- An answer over the caps (50,000 tokens, 10,000 highlights, 5,000 problems, 2,000 notes, 5,000 gutter marks)
  is cut at the cap, and the Message Log says so once.

**Large files.** Decorators aren't asked above the large-file threshold (50,000 lines by default), where the
language servers stop too.

**Where each kind goes.**

| Record | Path | Notes |
|---|---|---|
| `TokenStyle` | Converted to `SemanticToken`s with `plugin-<role>` classes and merged in `HighlightPass` | Laid over TextMate. LSP semantic tokens win where both colour the same characters (decision 3) |
| `Highlight` | A new `PluginHighlightOverlay` at a new `OverlayLayer.PLUGIN` (55, between TODO and log) | Clone of `OccurrenceHighlightOverlay`: canvas, visible lines, 1×1 when empty |
| `Problem` | Merged with the buffer's LSP diagnostics before `setLspDiagnostics`, `source` = the plugin's name | Squiggles, stripe, hover, Next Problem and the Problems panel all come free |
| `InlineNote` | A new map read by the existing inlay factory in `BufferInlays` | Drawn after hints and before code lenses; click → `clicked` |
| `GutterMark` | A new column in the gutter cell (`FoldManager`, just before the line numbers), only while some decorator has marks in that buffer | The column costs no width when unused; click → `clicked` |

**Cost when unused.** With no decorator registered, nothing is created: no overlay, no gutter column, no
merge step in `HighlightPass`, no pass scheduled. That keeps the no-regression rule easy to check. `perf-ab`
must show no change with no decorator, and the typing numbers with the example decorator are reported in the
PR.

## Not in level 2

- **Plugin CSS.** Roles only. A plugin stylesheet would let a plugin restyle Editora itself. It can come later
  as its own level.
- **Decorating the Project Map or tool windows.** Text editors only.
- **Edits from decorations.** A problem has no quick fix yet (a later level could add `Problem.fixes`).
- **Buffer events in general.** Pull covers decorations. Events for other uses stay a separate design.
- **Untitled buffers.** They have no path and are skipped.

## Building it (one PR, done)

1. The API types, `PluginApi.VERSION = 2`, `plugin-api.txt` at level 2, `PluginApiJarTest` and
   `PluginApiCompatibilityTest` green.
2. `PluginDecorations` in `ui` (per window): registry, scheduling, versions, caps, failure handling. Unit tests
   with a fake decorator and `OffFx.runnerForTest`.
3. The five mappings, each with an FX test that a decorator's record shows up where it should (overlay spans,
   squiggle + Problems row, inlay node, gutter node, token class) and moves with an edit.
4. Clicks → `clicked`, on the FX thread.
5. `examples/decorator-plugin` (TODO-age or a CSS colour preview), docs in `docs/plugins.md` (with the
   "no gutter-marker contributions" limitation removed) and `user-docs/guide/plugins.md`. All 8 catalogs for
   the new Message Log and Problems strings.
6. `scripts/perf-ab.sh` against master: unchanged with no decorator, typing with the example decorator in the
   PR body.

Rough size: 1,500 to 2,500 lines with tests. Above the 2,000-line review mark, so it needs `adl-reviewed`.

## Decisions (all taken as recommended)

1. **Pull (a decorator Editora asks) or push (methods on `ActiveEditor`)?** Recommended: pull, for the reasons
   above. Push is simpler to explain but leaves every plugin to track edits.
2. **Theme roles only, or plugin colours too?** Recommended: roles only at level 2.
3. **Who wins on token colours: the language server or the plugin?** Recommended: the language server. A
   plugin colouring a language it doesn't own is adding to it, not replacing it.
4. **Plugin problems in the Problems panel?** Recommended: yes, with the plugin's name as the source, and
   counted in the status bar like LSP problems.
5. **A per-plugin "Show decorations" switch in Settings → Plugins?** Recommended: yes, on by default. A noisy
   plugin can then be quietened without turning it off.
6. **Level 2 alone, or wait and bundle other API work (buffer events, per-plugin settings) into it?**
   Recommended: ship level 2 alone. Levels are cheap, and a plugin names only the level it needs.
