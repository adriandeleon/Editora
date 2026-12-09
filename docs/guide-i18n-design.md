# Translating the user guide: design

Status: agreed, 2026-12-09 (decisions at the end). Phase 1 is the first pull request, phase 2 the second, phase 3
the third; phase 4 is a fourth, opened alongside phase 3.

The UI speaks English plus ten languages (`de es fr it pt nl pl ru zh hi`; ru, zh and hi arrive with PR #2195). The
website speaks the same ten since editora-website PR #174, but it left the user guide in English. This round
translates the guide in [`user-docs/`](../user-docs/README.md): 90 pages, about 236,000 English words, so about 2.4
million words over ten languages.

## File layout

```
user-docs/
  guide/<slug>.md                      English, the source (unchanged)
  commands/<id>.md                     English only (see below)
  screenshots/docs/…                   shared by every language
  i18n/<lang>/guide/<slug>.md          one translated page; <lang> is the app's code (zh, not zh-Hans)
  i18n/<lang>/glossary.md              the language's page titles and sidebar group names
  i18n/README.md                       the translation rules
```

A separate tree, not a suffix such as `git.de.md`, because the website's `SyncDocs` mirrors every `*.md` at the top
of `user-docs/guide/` into its `docs` collection: a suffixed file would become an English page with the slug
`git.de`. The tree also matches the website's own `src/content/features-i18n/<lang>/<slug>.md`.

A translated page's front matter:

```yaml
---
title: Git
description: "Die eingebaute Git-Integration: …"
source: 3f9a1c0b2d4e
---
```

- `title` and `description` are translated; the same YAML rules hold as for English pages (quote a value with `: `).
- `category` and `order` are **not** repeated. They come from the English page, so the sidebar has one order in
  every language; the category names come from the language's `glossary.md`.
- `source` is the first 12 hex digits of the SHA-1 of the English page it was made from (the file's bytes, LF line
  endings, which `.gitattributes` guarantees). The same scheme as the website's `features-i18n`.

The body keeps the English page's Markdown structure exactly: the same headings at the same levels in the same order,
the same fenced code blocks byte for byte, the same link targets, images, tables and inline code spans (command ids,
key chords, paths, settings keys). Only prose, link text, image alt text and captions, and table cells that are prose
change. UI names use the app's catalog for that language (`messages_<lang>.properties`), so the page says what the
user sees: **Einstellungen → Versionskontrolle → Git**, not a fresh translation.

### Heading anchors

The guide links 930 anchors (`/docs/git#staging`, `#see-also`), and the app links some too (Update dialog,
Settings' *Help for*). A translated heading would get a translated id (`#bereitstellen`) and every such link would
land at the top of the page. So a translated heading keeps its English id: the website assigns the ids of the
English page's headings by position (a small rehype step on translated pages), which is why the heading sequence
must match. The check below enforces that.

### `commands/` and `screenshots/`

- `user-docs/commands/` (one page today, `view.toggleReadOnly.md`) stays English: the website's per-command pages are
  English-only, and their titles already come from the catalogs.
- Screenshots stay the English shots. Translated pages embed the same `/screenshots/docs/<name>.png` paths with
  translated alt text and captions. Per-language shots would be 10 × 252 pictures (and their dark twins) to retake
  every release; not worth it while the translations are unreviewed.

## Keeping translations in sync

An English page changes in most feature pull requests, and nobody can retranslate ten languages in each one. So:

- **Stale is reported, not a failure.** A translation whose `source` is not the English page's current hash is
  stale. An out-of-date translation is better than none, as the website decided for its feature pages. The guard
  test prints the stale pages; `java scripts/GuideTranslations.java status` prints a language × page table
  (current / stale / missing), and `… stale de` lists one language's stale pages with the English diff since its
  source (found by searching the English page's history for the commit whose blob has that hash).
- **Broken is a failure.** `UserGuideTranslationsTest` (`@Tag("guard")`, so it runs in the pre-push guard set) fails
  on: a language the app does not have; a translated page with no English page (orphan, for example after a
  rename); front matter without `title`/`description`/`source`, with `category` or `order`, or that YAML cannot read;
  and, for a current translation only, any structural difference from the English page (headings, code blocks, link
  targets, images, inline code spans, table shape). A stale page is exempt from the structural comparison, since its
  English page has moved on. Every page, stale or not, also fails on bold or italics that CommonMark would not render
  as written (a `**` closing after punctuation and right before a letter, common in Chinese: `**设置…**按钮`).
- `java scripts/GuideTranslations.java stamp <lang> <slug>` writes the current hash into a page after it has been
  retranslated, so nobody computes hashes by hand.

## The app: which language Help ▸ Documentation opens

The app does not render Markdown; it serves the website's HTML build of the English guide from `127.0.0.1`
(`AppDocs`, [bundled user guide](building-and-packaging.md#bundled-user-guide)). The installers stay English-only
(decision 3), so a translated page is read on the website.

- Every docs link the app makes is a website URL (`AppInfo.docsUrl()` + page + anchor). `AppDocs.localize` first asks
  `GuideTranslations` whether the UI language (`Messages.current()`) has that page; if it does, the link goes to
  the website's translated page, `https://editora-project.dev/de/docs/git/#staging`. Otherwise it goes to the bundled
  English page as before, or to the English website page in a build without the bundle. That is the per-page
  fallback.
- The translated URL has no version segment. The website translates the current release only (archived versions
  stay English), so `/de/docs/v-0.32.0/…` would disappear at the next release; the stable `/de/docs/<slug>/` keeps
  working, at the cost of describing the newest release rather than exactly this one.
- Which pages exist comes from `com/editora/web/guide-translations.txt`, one line per language listing its
  translated slugs, written by `java scripts/GuideTranslations.java index` and held to `user-docs/i18n/` by the guard
  test. A few kilobytes; read once, on the link classifier's background thread where `localize` already runs. No
  FX-thread or hot-path work.
- The switch is off (`GuideTranslations.WEBSITE_SERVES_TRANSLATIONS = false`) until the website renders
  `/<lang>/docs/`; otherwise a German user would land on a 404. The website pull request that adds the translated
  guide flips it in the next Editora change.
- Command pages (`/docs/v-…/commands/<id>`) and the Pauta page are not guide pages and stay English.
- `RenderAppDocs` leaves `user-docs/i18n/` out of its fingerprint, so a translation-only change does not re-render
  the local bundle (about 30 s) for nothing.

## The website (design only; a later pull request there)

- `SyncDocs` gains a fourth mirror: `user-docs/i18n/<lang>/guide/*.md` → `src/content/docs-i18n/<lang>/`.
- A `docsI18n` collection (id `<lang>/<slug>`, schema `title`, `description`, `source`) and routes
  `src/pages/[lang]/docs/index.astro` (the introduction) and `src/pages/[lang]/docs/[slug].astro`, current version
  only, at `/<lang>/docs/<slug>/`. Archived versions stay English.
- A page with no translation is not emitted under `/<lang>/docs/` (the website's decision 2: no English copies under
  a language prefix). Links to it from translated pages go to English; the link middleware already does this.
- Links inside a translated page (`/docs/git#staging`) go to `/<lang>/docs/git/#staging` when that page is
  translated, to the English page otherwise.
- A rehype step gives translated headings the English page's ids by position.
- The sidebar takes `category`/`order` from the English page, titles from the translation, and the category names
  from `user-docs/i18n/<lang>/glossary.md` (its *Sidebar groups* table), which the translations use too.
- `check:i18n` reports missing and stale guide translations next to the feature pages.
- `build-app-docs.mjs` keeps copying only `/docs/` (English), so the installers do not grow.
- Pagefind splits its index by `<html lang>`, and search on a translated page already merges the English index.
- When that ships, flip `WEBSITE_SERVES_TRANSLATIONS` in Editora.

## Size

The installers do not change (English-only bundle). The translated Markdown adds about 20 MB to the repository over
the four phases.

## Phasing

90 pages × 10 languages is about 900 files and 2.4 million words. One pull request with all of it is unreviewable,
and the translation itself is many hours of agent work. Proposed phases, each a pull request with all ten
languages, most-read areas first (the order the sidebar and the app's own links lead people):

| Phase | Pages | English words | Translated words |
| ----- | ----- | ------------- | ---------------- |
| 1 | Design, plumbing, tests, and *Getting started* (introduction, getting-started, keymaps, vim, configuration), *Customization* (3), *Navigation* (2), *Help* (faq, troubleshooting, doctor, activity, cli): 15 pages | 35,500 | 355,000 |
| 2 | *Editing* (8), *Workspace* (11), *Version control* (5): 24 pages | 67,700 | 677,000 |
| 3 | *Code intelligence* (4), *Run & debug* (14), *Integrations* (3), *Tools* (5): 26 pages | 90,500 | 905,000 |
| 4 | *Languages* (25 pages) | 42,600 | 426,000 |

Each phase leaves the app working: untranslated pages fall back to English page by page. Markdown is not production
code, so no phase trips the 2,000-line `Risk review` rule; the plumbing is small and touches no risk path.

Translations are machine-made with the app's catalogs as the glossary and need review by native speakers; each pull
request says so.

## Decisions (adl, 2026-12-09)

1. Four phases, each one pull request with all ten languages, in the order above.
2. A stale translation is reported, not a CI failure. Structural breakage still fails.
3. The installers carry the English guide only; translated pages are read on the website.
4. `user-docs/commands/` and the screenshots stay English; alt text and captions are translated.
