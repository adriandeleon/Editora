# Gemtext: a language plugin

A plugin that brings a language and nothing else: [Gemtext](https://geminiprotocol.net/docs/gemtext.gmi), the Gemini
protocol's markup, as a TextMate grammar and its entry in `plugin.json`. No code, no jar, no build.

```
gemtext/                          (the install folder name = the plugin id)
├── plugin.json                   "languages": the language's id, name, grammar, extensions
└── grammars/
    └── gemtext.tmLanguage.json   the TextMate grammar (scope text.gemini)
```

To try it, copy the folder into `<configDir>/plugins/gemtext/` (or zip it and use Settings → Plugins → Install from
File…), tick it in Settings → Plugins and open `sample.gmi`: it highlights at once, with no restart. Untick it and the
file is plain text again.

A plugin can bring a language server the same way, with `"languageServers"` in the schema of
`language-servers.json`. The user guide's [Plugins](../../user-docs/guide/plugins.md#languages-and-language-servers)
page has the whole manifest reference.
