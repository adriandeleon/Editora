---
title: HTML
description: Tag auto-close and rename, comments and indentation inside style and script, links you can follow, markup checks, templates and formatting.
category: Languages
order: 8
---

Files ending in `.html`, `.htm` and `.xhtml` open as HTML. Most of what this
page describes works out of the box: highlighting, tag editing, comments,
folding, Structure, spell checking, snippets, following links, markup checks
and Format Document need nothing installed. The
[HTML language server](/docs/html-language-server) adds completion, hover,
problems in embedded CSS and JavaScript, and its own formatter. The
[live preview](/docs/html-live-preview) opens the page in your browser and reloads it as
you edit.

## Opening HTML files

Besides the three extensions, a file whose name says nothing (no extension)
opens as HTML when it starts with `<!doctype html` or an `<html>` tag, in any
case, after an optional byte-order mark, blank lines and `<!-- -->` comments.
A `.txt` file stays plain text.

**Templates** open as HTML too:

- Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS and Elixir's EEx and
  HEEx files (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) are **HTML
  Template** in the status bar. EEx and HEEx colour the Elixir in them as
  Elixir: `<%= %>`, and in HEEx `{@assigns}` and attributes such as
  `:if={…}`, with `<.component>` tags.
- Handlebars files (`.hbs`, `.handlebars`) are **Handlebars**.

Both get the HTML colours, tag auto-close and rename, folding, Structure,
spell checking, the HTML snippets and `<!-- -->` comments (a line of template
code gets the engine's own comment; see
[Comments and indentation](#comments-and-indentation)). The HTML language
server reads an HTML Template with its template tags blanked out, so the
HTML around them gets completion, hover, tag pairs and the outline, and the
template syntax is never reported as an error. Templates are not formatted
(see [HTML Templates on the server](/docs/html-language-server#html-templates)).
Handlebars files get the server's completion, hover and formatting as they
are. A template named after the file it renders,
such as `nginx.conf.j2`, `config.yml.erb` or `theme.css.liquid`, opens in that
file's language instead, so an Ansible or Chef template is not called HTML.
`page.html.erb` stays an HTML Template. To pick a language yourself, click the
language in the status bar (see [Languages](/docs/languages#when-the-file-name-says-nothing)).

## Editing tags

- **Auto-close.** Typing the `>` that ends a start tag inserts its end tag
  after the caret: `<section>` gives `<section>|</section>`. Void elements
  such as `<br>`, `<img>` and `<input>` get none.
- **Typing the end tag anyway.** If you type `</section>` by habit, the `/`
  joins the end tag that is already there and the rest steps over it, so you
  do not get a second one. Only the end tag of the element you are closing is
  joined: typing `</b>` inside `<p>Hello <b>world|</p>` writes `</b>` before the
  `</p>`. Tag names match in any case. No completion list pops up while you
  type over it.
- **Auto-rename.** Editing a start tag's name renames its end tag, and the
  other way round. Where the language server knows which tags pair up (the
  HTML server, lemminx for XML, the TypeScript server for JSX and TSX tags,
  fragments included, and the Astro server), Editora asks it once the caret
  rests in a tag name, and follows its answer. Typing a space or anything else
  that cannot be part of a name ends the pairing, so `<div class` does not
  rename the end tag. One Undo takes back a keystroke and its renamed partner
  together.
- **Attribute quotes.** In a start tag, typing `=` straight after an attribute
  name inserts the quotes chosen in **Quotes after a typed or completed =**
  (Settings → Editor → Editing, beside **Auto-close HTML/XML tags**), with the
  caret inside: `<a class=` gives `<a class="|">` with *Double quotes* (the
  default), or `<a class='|'>` with *Single quotes*; *No quotes* leaves the `=`
  alone. The same choice applies to an attribute chosen from the language
  server's completion, and it can be changed with language servers off.
  - Angular bindings count as attribute names: `=` after `(click)`, `[value]`,
    `[(ngModel)]` or `*ngIf` brings its quotes too, as in
    `<button (click)="|">`.
  - If you type the same quote yourself next, it is taken as the opening
    quote, so typing `class="x"` still gives `class="x"`.
  - Typing the other quote replaces the pair, so typing `class='x'` gives
    `class='x'` even with double quotes chosen.
  - A space or `>` typed while the pair is still empty takes the pair back,
    so typing `a=>` gives `a=>`.
  - No quotes are added inside template tags (`{% %}`, `{{ }}`, `<% %>`), or
    in the code of a `<script>`, even a long one.

  This is part of auto-close, in HTML pages and templates, not in XML.

Auto-close and auto-rename are on by default. Turn them off with **Auto-close
HTML/XML tags** and **Auto-rename paired HTML/XML tag** in Settings → Editor →
Editing, or with *View: Toggle Auto Close Tags* (`view.toggleAutoCloseTags`)
and *View: Toggle Auto Rename Tag* (`view.toggleAutoRenameTag`).

## Comments and indentation

**Edit: Toggle Comment** (`edit.toggleComment`; `M-;` in the Emacs keymap,
Ctrl+/ in the others, ⌘/ on macOS) uses the syntax of where the selection is:

- `<!-- -->` in the markup,
- `/* */` inside a `<style>`,
- `//` inside a `<script>`.

On a line that holds the tags as well, such as `<script>init()</script>`, only
the code is commented, with `/* */`. A selection that runs from the markup into
a script or style is refused, and the status bar says *The selection runs from
the HTML into a script, style or PHP block: comment each part on its own*. The
content of `<script type="text/x-template">` counts as markup.

**In a template**, a line that holds template code (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) is commented in the engine's own syntax, because an HTML comment does
not stop a template engine: `<!-- {% include "x" %} -->` still includes, and
`<!-- <% deleteAll() %> -->` still runs.

| Engine | Files | Comment |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | each tag becomes a comment tag: `<%= x %>` gives `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, with each tag a comment tag: `{{x}}` gives `{{!x}}` |

Mustache has no block comment: its `{{! }}` ends at the first `}}`, so a
commented line would end early. Each tag on the line becomes a comment tag
instead (`{{{x}}}` gives `{{!{x}}`, and a comment `{{! c}}` gives `{{!! c}}`),
and the line is wrapped in `<!-- -->`. Uncommenting undoes both.

In ERB and EJS, a tag that is already a comment (`<%# note %>`) gets a second
`#` when you comment the block it is in, and uncommenting takes one `#` off
every tag, so commenting and uncommenting a block gives back your own
`<%# … %>` comments.

A `.html` page is judged by what it uses:

- `<% %>` is ERB.
- `{%` or `{#` is Liquid in a page with front matter or under `_includes/` or
  `_layouts/` (Jekyll). Otherwise it is Django or Jinja, and each line gets its
  own `{# #}`, since Django's comment is one line only.
- Handlebars blocks (`{{#each}}`, `{{/if}}`) take `{{!-- --}}`.
- Go template actions (Hugo's `{{ if }}`, `{{ range }}`) take `{{/* */}}`.
- A page with only Angular or Vue `{{ value }}` keeps `<!-- -->`.

Lines with no template code keep `<!-- -->`, and a comment that would nest is
refused.

**In a PHP file** the HTML part is commented with `<!-- -->`, and the code of a
line that opens a PHP block is commented inside it: `<?php echo 1; ?>` gives
`<?php /* echo 1; */ ?>`. A selection that starts on a bare `<?php` line
comments the code lines below it. On a line with only `<?php`, or an `<?=`
echo, the status bar says *This line opens a PHP block: comment the code after
the opener, or select the lines below it*.

**Enter** after a start tag indents the next line. Inside a `<script>` or
`<style>`, Enter follows the brace rules instead: it indents after `{`, and a
typed `}` lines up with its opener. Enter between `<style>` and `</style>` (or
`<script>` and `</script>`) opens an indented line and puts the end tag on its
own line below.

**Tab** in a line's leading whitespace re-indents it:

- In an inline `<script>` or `<style>`, Tab follows the braces of the code
  there. The first code line sits one level inside the start tag, and
  `</script>` lines up with `<script>`.
- On a line inside `<pre>` or `<textarea>` (or `<listing>`, `<xmp>`,
  `<plaintext>`), Tab keeps the line's whitespace and moves the caret to the
  end of its indent. On a blank line, or with the caret mid-line, it inserts
  one indent.

These lines are never sent to the language server to re-indent, so code and
preformatted text are not pushed to the markup's indent.

Enter and Tab find the `<script>` or `<style>` they are in the way a browser
does, reading back up to 100,000 characters: a long inline script keeps the
brace rules all the way down, and a string in a script that holds `'<style>'`
or `'<pre>'` does not end it, since only `</script>` does.

## Folding and Structure

Elements that span several lines fold. Without the language server, Editora
folds them itself: tag names match in any case (`<DIV>`…`</div>`), void
elements open nothing, and the content of `<script>` and `<style>` is skipped,
so a script holding `a < b` does not break the folds below it. With the server
running, its folding ranges are used (see
[Folding and selection](/docs/lsp-editing#folding-and-selection)).

**Structure** outlines the page:

- **With the server**, Structure, **Structure: Jump…** and the breadcrumbs list
  every element, repeated siblings included (every link of a `<nav>`, a second
  `<script>`), and the functions of every inline script.
- **Without it**, Editora labels elements the way the server does
  (`header#hero.card`, tag then `#id` then `.class`) and lists the elements that
  span several lines, plus one-line headings (`<h1>` to `<h6>`) and elements
  with an `id`. Omitted end tags, void elements and script content are handled.
  The XML server's **Structure element limit** (see
  [XML settings](/docs/xml#xml-settings), 5,000 by default) caps how many are
  listed.

![widget.html with the Structure tool window open and no language server: html, head, body, main.widget, h1, p#count.count and div.buttons, each with its line](/screenshots/docs/html-structure.png "Structure without the language server: elements labelled tag, then #id, then .class.")

## Spell checking

In an HTML page the text visitors read is checked, and comments. Tags and
attribute names are not, and neither are most attribute values. The values
visitors do read are checked: `alt`, `title`, `placeholder`, `aria-label` and
`aria-description`. The content of `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` and `<var>` is skipped, while the rest of a line that holds
an inline `<script>` is still checked. A tag mentioned inside a comment does
not turn checking off, and its name is not checked as a word. Template
expressions and tags (`{{ … }}`, `{% … %}`, `<% … %>`) are skipped wherever
they are, in `title` and `alt` values too; template comments (`{# #}`,
`<%# %>`) are checked as prose. See
[Spell checking](/docs/languages#spell-checking).

## Snippets and new files

Snippets cover the elements by name, with `div.` and `div#` forms, `!` and
`html5` for a whole page, and CSS and JavaScript snippets inside `<style>` and
`<script>`; see [HTML snippets](/docs/snippets-templates#html-snippets).

**New File From Template** (`template.new`) has **HTML Page** (a minimal
HTML5 page) and **HTML Page + CSS** (the page and a stylesheet it links), both
with `<!DOCTYPE html>`, `UTF-8` and the viewport meta. **File: New File of
Type…** (`file.newFileOfType`) → **HTML** starts the same kind of page.

## Emmet

Tab after an [Emmet](https://emmet.io) abbreviation expands it, in HTML files
and HTML templates:

| You type | You get |
| --- | --- |
| `ul>li.item$*3` | a list of three items, classed `item1` to `item3` |
| `nav>a{Home}+a{About}` | a nav with two links |
| `.card>h2+p` | a `div` of class `card` holding a heading and a paragraph |
| `table>tr*2>td*3` | a two-row, three-column table |
| `form>label+input[type=email name=email]` | a form with a labelled field |

The syntax is Emmet's: an element name (none gives `div`, or what the parent
implies: `li` in a list, `td` in a row), `#id`, `.class`, `[attr=value]` and
`{text}`; `>` goes in, `+` adds a sibling, `^` climbs out, `*N` repeats and
`(…)` groups. `$` numbers a repeated element (`$$` pads it, `$@3` starts at 3,
`$@-` counts down). Empty attributes and elements are tab stops: Tab moves
through them, as in a snippet. Text in braces may hold spaces.

Tab expands only what is clearly an abbreviation: one that uses an operator, or
names a single HTML element. A plain word such as `hello`, `file.txt` or
`self-contained` stays as typed, and so does anything in a `<script>`, a
`<style>`, inside a tag or inside a template tag (`{{ … }}`, `{% … %}`). When a
snippet's trigger ends an abbreviation (`ul>li`), the whole abbreviation
expands; a trigger typed on its own (`a`) is still the snippet. **Emmet: Expand Abbreviation** (`emmet.expandAbbreviation`)
expands any abbreviation, a custom element such as `my-card` included. **Expand
Emmet abbreviations with Tab in HTML** in Settings → Snippets turns the Tab
expansion off.

## Following links

**Go to Definition** (`lsp.gotoDefinition`: `M-.` in the Emacs keymap, F12 in
the VS Code, CUA and Sublime keymaps, Ctrl+B in IntelliJ's) or **Ctrl/Cmd-click**
on an `href`, `src`, `poster`, `action` or similar attribute opens the file it
names. This works with or without the HTML language server, and with LSP off.

Editora resolves the link itself first, the way a browser does, and asks the
language server only when that names nothing on disk:

- The page's `<base href>` is followed, a `?query` is dropped, `%20`, `%23` and
  other escapes are decoded. So a cache-busted `style.css?v=3`, a page that
  uses `<base href>` and a file named `C#notes.html` (linked as
  `C%23notes.html`) open their file, with the HTML server running too.
- A root-relative link (`/css/site.css`) starts from the root the
  [HTML language server](/docs/html-language-server) has for the page, whether
  or not a server is running: the project for a page in it. For a page outside
  the project, it is the nearest folder, from the page's own up, with a
  `package.json` or `.git` (one in your home folder or above it does not
  count), else the page's own site, the folder holding its top `index.html`,
  as the [live preview](/docs/html-live-preview#what-is-served) finds it. The
  [markup checks](#markup-checks) use the same root.
- A link with a `#fragment` opens the file at the element whose `id` (or `<a
  name>`) matches. A link that is only `#top` moves within the page. A fragment
  that names no element says *No element with id "top"*.
- A link to a folder opens its `index.html`. A folder without one says
  *pages/ is a folder with no index.html*.
- A web address asks **Open https://… in the browser?** with **Open**, every
  time, and then opens in your browser.
- A link to a file that does not exist says *File not found: missing.html*.
  `mailto:`, `javascript:` and template values (`{{ url }}`) say *Nothing to
  open for …*.

## Markup checks

Editora checks an HTML page's markup itself and marks three things as
warnings:

- an element that is never closed: *Element \<div\> is not closed*;
- an end tag that closes nothing: *End tag \</span\> closes no open element*;
- a link to a local file that does not exist: *File not found: missing.html*.

Elements whose end tag is optional (`<li>`, `<p>`, `<td>`, `<option>` and the
others HTML allows), void elements, comments and the content of `<script>` and
`<style>` never count. As in a browser, `/>` closes only a void element or an
element inside `<svg>` or `<math>`: `<div/>` and `<x-icon/>` open their element,
and a minified `<a href=/about/>` is an ordinary start tag.

**Angular templates** are compiled by Angular, which closes any element with
`/>`, so `<app-header />` is closed there. A page counts as an Angular template
when it is a `*.component.html` file, when an `angular.json` sits in a folder
above it (up to the project root), or when it uses Angular syntax (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) outside
code it only shows. A plain HTML page still reports `<my-el />` as not closed.

The missing-file check looks only at links whose last part has an extension, so
routes like `/about` and `docs/` are not flagged, and skips web addresses, form
`action`s and `<base>`. It runs only for pages on this machine. A link is not
reported when the file is there for the site's build tool:

- a root-relative link (or any link under a root-relative `<base href>`) names
  a file in the project's `public/` or `static/` folder (Vite, Create React
  App, Angular, SvelteKit, Hugo); without a project, those folders beside the
  page count;
- a page-relative link names a file at the same path under `public/` or
  `static/`, in a project whose root has a build tool's file: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) or `config.toml`. On a plain static site, with none of them, a
  page-relative link whose file exists only under `public/` is reported as
  missing, since nothing will serve it from there;
- `assets/` is not one of these folders (Angular serves `src/assets` at
  `/assets/`, and Hugo builds its `assets/` rather than publishing it): a link
  to `img/logo.png` whose file is only at `assets/img/logo.png` is reported as
  missing;
- in an Angular template, a page-relative link names a file in the app's source
  folder (the nearest folder above holding an `index.html`, usually `src/`) or
  in the project's `public/` or `static/`, so a component's `assets/logo.svg`
  is found in `src/assets/`;
- the link holds a build placeholder such as `%PUBLIC_URL%`;
- a missing `.css` has a `.scss`, `.sass` or `.less` source of the same name
  in the same folder (Jekyll builds `assets/css/style.css` from one).

A root-relative link starts from the same root as
[Go to Definition](#following-links), for a page outside the project too.

The marks follow the disk: creating, deleting or renaming a linked file updates
them without an edit to the page.

**Template pages.** A `.html` page that uses template syntax (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) is not checked for unclosed elements and stray end tags, since
its tags are split across files; its links still are. The same goes for a page
in a template folder (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` or `includes/`) between the project root and the
page. A page that only has Angular or Vue `{{ value }}` is checked as usual.
Template syntax counts only in the page's own markup, not in code it shows or
holds as data: a page that shows `{% if %}` in a `<pre>` or `<code>` (or a
`<textarea>`, comment, `<style>` or `<script>`), or keeps an Underscore
template in a `<script type="text/template">`, is still checked for unclosed
elements, and still formats.

With the HTML language server, these warnings join the server's own
diagnostics in the Problems window and the problem counter, with `editora` as
their source. Without it, they show as squiggles in the page, with the message
on hover, but not in the Problems window.

The checks apply to `.html` and `.htm` files, not to `.xhtml` or templates. They
are on by default; turn them off with **HTML markup checks** in Settings →
Editor → Editing.

## Related File

**Go: Related File** (`nav.relatedFile`) from a page offers the stylesheets and
scripts it loads (`<link href>`, `<script src>`) first, the ones that exist.
From a `.css`, `.js` or `.mjs` file it offers the project's pages that load it.
That direction reads the project's indexed pages, so it needs the
[symbol index](/docs/code-navigation#go-to-symbol-in-project). See
[Go to Related File](/docs/code-navigation#go-to-related-file).

## Formatting

**Format Document** (`lsp.formatDocument`: `C-c l f` in the Emacs keymap,
Shift+Alt+F in the VS Code, CUA and Sublime keymaps, Ctrl+Alt+L in IntelliJ's)
formats an HTML file with or without the language server.

**With the server**, its formatter is used, with the settings on the
[HTML card](/docs/html-language-server#settings--lsp--html):

- The content of `<pre>`, `<code>` and `<textarea>` is left exactly as written,
  so code samples and a textarea's default value keep their spaces. `<script>`
  code is never reflowed as HTML; it is formatted as JavaScript.
- Editora keeps the final newline itself, rather than the server: the file
  ends with one when its EditorConfig `insert_final_newline` says so, else when
  the project's `html` object sets `format.endWithNewline`, else when it had one
  before. So no blank line appears before each `</style>`, and formatting a
  page that is already formatted says *Already formatted* and leaves no undo
  step, with `insert_final_newline = true` too.
- Code in a `<script>` gets VS Code's JavaScript spacing
  (`function f() { return 1 }`), and a `<style>` VS Code's CSS formatting.
- Long lines wrap at the file's EditorConfig `max_line_length` (never, for
  `off`), else at **Wrap lines at column** (120 by default).
- The indentation is the file's own: EditorConfig's `indent_style` and
  `indent_size`, else what the file already uses.

**Format Selection** formats only the selected lines. When the server times
out, stops or refuses, the status bar says *Format failed: …* with the reason
rather than *Already formatted*.

**Without the server** (LSP off, or no HTML server running), Editora's own
formatter puts one block element per line and indents by nesting, in the
file's indent unit.

- Only block elements get a line of their own. Everything else stays in the
  line of text it is in: `<select>`, `<textarea>`, `<svg>`, `<video>`, custom
  elements, and a comment inside a word (`foo<!-- x -->bar`), so formatting adds
  no spaces to the rendered page.
- The content of `<pre>` and `<textarea>` is kept exactly. The code in a
  `<style>`, or in a JavaScript or JSON `<script>`, keeps its own relative
  indents and moves with its start tag, one level inside it, and an end tag on
  its own line lines up with the start tag. When a string in the code runs over
  lines, only the end tag moves.
- Any other script, such as a `<script type="text/x-template">` holding a
  Vue or Underscore template, is kept exactly as written.
- In a page that uses Angular's control flow, the lines of an `@if`, `@for`,
  `@switch`, `@case` or `@defer` block (and after an `} @else {`) are indented
  one level inside it, and the `}` that ends it lines up with its `@`.
- Your line breaks around text are kept, and up to one blank line in a row.

It says *Formatted with the built-in HTML formatter*. When a tag, comment,
script or `<pre>` is left open, it says *Not formatted: a tag, comment, script
or \<pre\> is left open* and changes nothing.

**Template pages are not formatted**, with the server or without it: a `.html`
page that uses template syntax (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) in its own markup, as for the
[markup checks](#markup-checks), is left alone with *Not formatted: this page
uses template syntax*, since a formatter would break its tags. In an HTML
Template file (Jinja, Twig, ERB…), which no server reads, Format Document says
*No formatter available for this file*, with LSP on or off. Handlebars files
(`.hbs`) still format with the server.

## More on HTML

- [HTML language server](/docs/html-language-server): installing the HTML language server, the completion, hover and checks it adds, the colour picker, its settings, and what it does not do.
- [HTML live preview](/docs/html-live-preview): open an HTML page in your browser from Editora's local server and have it reload as you type, for local, encrypted and remote files.
