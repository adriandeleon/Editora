# Translating the user guide

Rules for the pages in `<lang>/guide/`, the translations of `../guide/`. Run commands from the repository root;
they need JDK 25 (`java` on the PATH). Design: [`docs/guide-i18n-design.md`](../../docs/guide-i18n-design.md).

A translation of `user-docs/guide/<slug>.md` into language `<L>` (the app's code: `de`, `zh`…) is
`user-docs/i18n/<L>/guide/<slug>.md`.

## Front matter

Exactly these keys, nothing else (no `category`, `order`, `beta`, `alpha`: they come from the English page):

```yaml
---
title: <translated title>
description: "<translated description, always in double quotes; escape an inner double quote as \">"
source: 000000000000
---
```

After writing a page, run `java scripts/GuideTranslations.java stamp <L> <slug>` to record the English page's hash in
`source:`. The hash is of the English page only, so editing your translation afterwards needs no new stamp; `check`
fails on an unstamped page. Quote `title` too when it contains `: ` or starts with one of `[ { & * ! | > % @ \` #`.

## The body: translate prose, keep structure

`java scripts/GuideTranslations.java check <L> <slug>…` compares your page with the English one and must print
`check: ok`. It requires:

- **Headings**: the same headings at the same levels in the same order (the website gives translated headings the
  English anchor ids by position, so never add, drop, merge or re-level a heading). Translate the heading text.
- **Fenced code blocks**: byte for byte the same, including comments and text inside them. Do not translate inside
  code blocks.
- **Inline code**: every `` `span` `` kept exactly, the same number of times (command ids like `view.toggleGit`, key
  chords like `C-x C-f`, settings keys, file names, values). You may move a span within the sentence, never change,
  drop, merge or add one. Don't put new backticks around translated words. `check` reads spans one line at a time,
  so if the English page breaks a span across two lines, don't copy the break: report it, and the English is fixed.
- **Escaped placeholders**: a `\<file\>` in prose or alt text keeps its backslashes. A bare `<file>` is read as an
  HTML tag and disappears from the page, so report one in the English page instead of copying it.
- **Links and images**: the same targets (`/docs/git#staging`, `/screenshots/docs/x.png`, URLs), the same count.
  Translate the link text, the image alt text and the quoted caption in `![alt](/path.png "Caption")`.
- **HTML tags** (`<kbd>`, `<a>`, `<br>`…): the same tags, the same count. Key names inside `<kbd>` stay as in English.
- **Tables**: the same number of rows (every line starting with `|`) and columns. Translate prose cells only.
- Keep the same paragraphs, lists, blockquotes, emphasis and line structure where you can; line wrapping may differ.

Keep in English: product and project names (Editora, Git, GitHub, GitLab, Maven, Gradle, VS Code, IntelliJ, Vim,
Emacs, JetBrains, Claude, language server names…), the theme names (Editora Light, Nord, Dracula…), font names,
command ids, setting keys, file names and paths, environment variables, command-line flags, and code.

## Shared glossary: page titles and sidebar groups

`<L>/glossary.md` lists, for your language, the translated title of every guide page and the name
of every sidebar group (Getting started, Editing…). Use those exact words when a page's `title`, a link's text or the
prose names a guide page or a group, so pages translated at different times agree. Your page's `title` is the
glossary's title for it. If two names would collide on a page (a heading "Start here" and the group "Getting
started"), keep the glossary's word for the group and word the heading differently.

## Use the app's own words

The UI is translated in `src/main/resources/com/editora/i18n/messages_<L>.properties` (English:
`messages.properties`). When the page names something the user sees (a menu, a command title, a Settings page or
label, a tool window, a dialog, a button, a status message), find its English text in `messages.properties`
(`grep -n '=Appearance$' …`), take the key, and use that key's value from `messages_<L>.properties` **exactly**.
A command's title has its family prefix ("View: Zoom In Text"): grep by the command id when the page gives one
(`grep -n '^command.view.textZoomIn=' …`), or by the title without anchoring the start. Menu names and menu paths
(**View → Zoom**) are the `menubar.*` keys. Some catalog lines are written `key = value` with spaces, so grep
`'^key *='` rather than `'^key='`. A label that is a whole sentence with a placeholder (`„{0}“ löschen?`) may
be paraphrased or put in parentheses rather than nested in quotes. Key names in prose and in `<kbd>` (Ctrl, Shift,
Enter, Esc, wheel → the language's word for mouse wheel) stay as the catalog writes them, which is the English key
name.
Bold Settings paths like **Settings → Appearance → Font** become the catalog's words for each step, joined with
` → `. Where the catalog has no entry, translate naturally and keep the English in parentheses the first time when
it helps the reader find it. Use the catalog's form of address (German and others use the formal "Sie": match
whatever the catalog does).

Language notes:
- `zh`: Simplified Chinese, full-width punctuation in prose (，。：；（）), a space between Chinese and Latin
  words or numbers. Bold must touch the text around it the way CommonMark allows: `**设置…**按钮` and
  `**信任。**项目` render as literal asterisks, because a closing `**` right after punctuation needs a space or
  punctuation after it. Put sentence punctuation outside (`**信任**。项目`) and a space after a label that ends in
  punctuation (`**设置…** 按钮`); the same goes for an opening `**` before punctuation (`看 **“设置”**`).
- `hi`: Hindi in Devanagari; keep technical words in Latin script where the catalog does.
- `pt`: the catalog mixes European and Brazilian Portuguese; write Brazilian Portuguese prose, but quote UI labels
  exactly as the catalog has them.
- `ru`, `pl`: mind grammatical case around quoted UI names; keep the label itself as the catalog has it, in bold.

The tone is the English page's: plain, direct, second person, short sentences. Translate everything (don't
summarize, don't skip sentences, don't add explanations).

## Finish

Run `java scripts/GuideTranslations.java check <L> <slugs>` until it prints `check: ok`, then
`java scripts/GuideTranslations.java index` to refresh the list the app reads. `UserGuideTranslationsTest` (a guard
test) checks the same, except that it only reports stale pages.

## Retranslating a stale page

`java scripts/GuideTranslations.java stale <L>` lists the pages whose English page changed and shows the English diff
since each was translated. Carry the change into the translation, then `stamp <L> <slug>`.
