---
title: "HTML language server"
description: "Installing the HTML language server, the completion, hover and checks it adds, the colour picker, its settings, and what it does not do."
category: Languages
order: 9
---

Part of [HTML](/docs/html).

The HTML server is **vscode-html-language-server**, from the
**vscode-langservers-extracted** npm package: the HTML, CSS and JSON servers
taken out of VS Code. One install gives all three
(`vscode-css-language-server` and `vscode-json-language-server` too). It is a
Node.js program, so it needs **Node.js**.

If language servers are off, the first HTML (or CSS) file a window opens asks
**Turn on HTML code intelligence?**, with **Turn on** and **Not now**. The
switch is **Enable LSP (language servers)** in Settings → LSP. See
[Language servers](/docs/lsp).

The server reads `.html`, `.htm` and `.xhtml` files, Handlebars files and
HTML Templates (see [HTML Templates](#html-templates)). It runs once per workspace root: the project, else the nearest
folder with a `package.json` or `.git` (one in your home folder or above it
does not count). A loose page of a static site with neither is rooted at its
[site root](/docs/html-live-preview#what-is-served), the same folder the live preview serves. Which
cases share a root with the preview is under
[What is served](/docs/html-live-preview#what-is-served). HTML files keep their server up to 50,000
lines.

## Installing it

**Install** on the banner of an HTML file, **Install…** on the HTML card in
Settings → LSP, Doctor's **Install…**, or **Install: Language Server…**
(`install.languageServer`) runs npm to put **vscode-langservers-extracted
4.10.0** into Editora's own folder, `plugins/lsp/web` under the
[config folder](/docs/configuration), not `npm install -g`. 4.10.0 is the
version Editora is tested with, not npm's latest. Only Node.js and npm are
needed. The banner says what Install does before you click:

> The HTML language server isn’t installed. Install adds
> vscode-langservers-extracted 4.10.0 with npm (it needs Node.js) to Editora’s
> own folder; the one package brings the HTML, CSS and JSON servers.

When a Node.js is chosen in the **Node.js** card under **Settings → Build
Tools** and has npm beside it, Install uses that npm, so it works with
nothing on your `PATH`; otherwise it uses the npm on your `PATH`. When neither
is found, the banner says so before you click: npm *was found neither on PATH
nor beside the Node.js chosen in Settings*, with the advice to install Node.js
or choose one in Settings.

The install also links the TypeScript libraries the HTML server looks for, so
JavaScript in a page gets the DOM and the standard library. A copy installed
with npm on its own (`npm install -g vscode-langservers-extracted`) cannot load
them: nothing completes after `document.` and there is no parameter help.
When the HTML server in use is such a copy, the first HTML page a window opens
says so on a banner, once:

> This copy of the HTML language server (from an earlier npm install) cannot
> load TypeScript’s libraries, so JavaScript in \<script\> gets no DOM or
> standard library completion. Update installs Editora’s own copy, which has
> them.

Its **Update** installs Editora's copy and moves the running servers to it.
The banner is not shown when the HTML command is your own.
[Doctor](/docs/doctor)'s HTML row warns about such a copy too
and offers **Update**.

With the HTML, CSS and JSON commands left blank in Settings → LSP, Editora
runs its own copy first, then one on your `PATH`. A command you set always
wins; a command that is just the default text
(`vscode-html-language-server --stdio`) counts as blank. The server runs on the
Node.js chosen in the **Node.js** card under **Settings → Build Tools**, else
`node` on your `PATH`. A project's `.nvmrc` or `.node-version` does not
change it, so an old Node.js pinned for the project cannot break the server.

## What the server adds

- **Completion** of elements, attributes and their values, with each item's
  MDN documentation beside the list as formatted text with a working **MDN
  Reference** link. CSS in a `<style>` or `style=""` completes like a
  stylesheet, and JavaScript in a `<script>` or `on…=""` attribute gets the DOM
  and standard library: completion after `document.`, parameter help and
  hovers. With auto-close on, the list does not offer the end tag Editora has
  already inserted. **Enter** and **Tab** accept the selected item while the
  documentation shows; links in it open with a click. The documentation panel
  is as tall as its text, up to a limit, so a long description is not cut
  short.
- **Two-step completions.** Accepting a CSS property opens the list of its
  values, and accepting a folder in an `href` or `src` opens the list of its
  files. The second list stays open, as if you had asked for completion
  there.
- **Hover** documentation for elements, attributes and CSS properties, opening
  at the start of its text.
- **Problems** in embedded scripts and styles (each can be switched off, below),
  with Editora's [markup checks](/docs/html#markup-checks) added.
- **Colour swatches.** A colour in a `<style>`, a `style=""` attribute or a CSS
  file shows a small square in its colour before it. The squares move with the
  text as you type before them; a square whose colour you replace disappears
  until the server answers again. A square opens the
  [colour picker](#colour-picker).
- **Structure** of every element, as [above](/docs/html#folding-and-structure).
- **Format Document** and **Format Selection**, as [above](/docs/html#formatting).

## Colour picker

Click a colour's swatch, or run **LSP: Pick Color…** (in the **Code** menu)
with the caret on or just after the colour, to change it:

- Pick the colour with the **Hue**, **Saturation**, **Brightness** and
  **Opacity** sliders, or type it in the hex field (`#f00`, `#ff000080` …).
- **Write as** lists the ways the language server writes that colour. The CSS
  server offers `rgb()`, hex, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` and
  `oklch()`; the form the colour is written in now is selected.
- **Enter** writes the selected form over the colour, as one undo step;
  **Escape**, or a click outside, closes without writing. **Tab** moves
  between the hex field, the sliders and the list, and **Up** and **Down** in
  the hex field move through the list.

Nothing is written if the file changed while the picker was open. A server
that offers no form for a colour still lets you rewrite a hex colour in its
own form (`#f00` stays three digits when the new colour fits).

## Settings → LSP → HTML

The HTML card in Settings → LSP has the server's switch, its command and
**Detected** line, and two groups of the server's own settings:

| Setting | Default | What it does |
| --- | --- | --- |
| **Formatting (HTML server)** | | |
| Wrap lines at column | 120 | Format Document wraps lines longer than this; 0 never wraps. A file's EditorConfig `max_line_length` wins |
| Attributes when formatting | Wrap only when the line is too long | How an element's attributes are laid out: also *One per line after the first*, *One per line, aligned with the first*, *One per line, each on a new line*, *Wrap when too long, aligned with the first*, *Keep as written* and *Keep as written, aligned with the first* |
| Keep content as written in | `pre`, `code`, `textarea` | The elements whose content Format Document leaves exactly as written, separated by commas. `<script>` code is always formatted as JavaScript, never as HTML |
| **Embedded code (HTML server)** | | |
| Check embedded scripts | On | Report problems in the `<script>` elements of an HTML file |
| Check embedded styles | On | Report problems in the `<style>` elements of an HTML file |

The quotes an attribute gets after its `=`, typed or chosen from completion,
are set in Settings → Editor → Editing, with **Quotes after a typed or completed
=** beside **Auto-close HTML/XML tags** (see [Attribute quotes](/docs/html#editing-tags)).
Searching Settings for *attribute quotes* finds it.

A project can set them for everyone who opens it, with an `html` object in its
`.editora/settings.json` (see
[Configuration](/docs/configuration#inside-a-project)). It uses the names of
VS Code's `html.*` settings, without the `html.` prefix:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

VS Code's dotted keys work too, inside the object (`"format.wrapAttributes"`)
or at the top level of the file with the prefix, as in a VS Code
`settings.json`:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

The keys are a `format` object (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) and `completion`
(`attributeDefaultValue`). `format.endWithNewline` is not sent to the server:
it is Editora's own final-newline choice when the file's EditorConfig says
nothing (see [Formatting](/docs/html#formatting)). A key the project leaves out keeps your
own setting.

The project's `html` settings apply as soon as its window opens a page, the
first one included, so Format Document uses them from the start.

A key Editora does not use, or a value of the wrong type, is ignored, and the
status bar names it once, as soon as the window opens a page, here for a
misspelt key: *Not used from
.editora/settings.json (html): format.wrapAtributes*. That includes
`customData` and `dataPaths`, which are not supported, and `autoClosingTags`,
which always follows Editora's own **Auto-close HTML/XML tags** switch.

Nothing in the object runs a program, so it applies in untrusted folders too.
It applies
only to the project's own files: a page from another folder opened in the same
window keeps your settings. A file's EditorConfig `max_line_length` and
`insert_final_newline` still win.

## HTML Templates

An HTML Template (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx and HEEx; see [HTML](/docs/html)) goes to the server as HTML, with its
template tags blanked out and every character left in its place:

- A tag that puts a value in the page (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) becomes a word of underscores. Inside
  `<script>` and `<style>` the code around it still parses, so
  `var count = {{ items|length }};` is not reported as an error, and
  `class="{{ cls }}"` is still an attribute value.
- A statement or comment (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) becomes spaces.

So the HTML around the template code works as in a page:
- completion of elements and attributes, even inside a `{% for %}` or an
  `<% if %>`;
- hover;
- the element pairs that **Rename Tag** edits together;
- the outline in Structure;
- links and colours;
- the server's checks of the page's `<script>` and `<style>`.

The template language itself is not understood. There is no completion of
template variables or filters, and an element opened in one `{% if %}` branch
and closed in another reads as two separate elements.

**Templates are never formatted by the server.** It sees only the blanked text,
so formatting would replace the template code with blanks. **Format Document**
and format on save leave a template as it is.

## What it does not do

- **No markup validation.** The server reports no unknown elements or
  attributes, wrong nesting or broken anchors; its only problems come from
  embedded `<style>` and `<script>`. Editora's own
  [markup checks](/docs/html#markup-checks) cover unclosed elements, stray end tags and
  missing local files.
- **No Emmet from the server.** Editora expands Emmet abbreviations itself; see
  [Emmet](/docs/html#emmet).
- **No formatting of HTML Templates.** See [HTML Templates](#html-templates).
