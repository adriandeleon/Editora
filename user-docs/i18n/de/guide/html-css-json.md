---
title: "CSS & JSON"
description: "Die CSS- und JSON-Sprachserver aus vscode-langservers-extracted, die mit dem HTML-Server installiert werden."
source: 51881141a9f8
---

CSS- und JSON-Dateien bekommen ihre Code-Intelligenz von den CSS- und JSON-Sprachservern.
HTML, sein Sprachserver und seine Live-Vorschau stehen auf der Seite
[HTML](/docs/html).

## Sprachserver

CSS- und JSON-Dateien verwenden **vscode-css-language-server** und
**vscode-json-language-server**, zwei der Server, die aus VS Code herausgelöst und
zusammen mit dem HTML-Server im npm-Paket
**vscode-langservers-extracted** veröffentlicht werden. Es sind Node.js-Programme, daher brauchen sie
**Node.js**. Sind Sprachserver ausgeschaltet, fragt die erste CSS-Datei, die ein Fenster öffnet,
**CSS-Code-Intelligenz einschalten?**, mit **Einschalten** und **Jetzt nicht**, wie
beim [Python-Angebot](/docs/python#language-server).

Eine Installation bringt die CSS-, JSON- und HTML-Server. **Installieren** im Banner,
**Installieren…** auf der CSS-, JSON- oder HTML-Karte unter Einstellungen → LSP, **Installieren…** in Doctor
oder **Installieren: Sprachserver…** legt vscode-langservers-extracted
**4.10.0** in Editoras eigenen Ordner; wohin es kommt, welches npm und Node.js es
verwendet und wie eine ältere Kopie aktualisiert wird, steht unter
[Installation](/docs/html-language-server#installing-it) auf der HTML-Seite. Die CSS- und JSON-Server
laufen auf demselben Node.js wie der HTML-Server: dem auf der Karte
**Node.js** unter **Einstellungen → Build-Werkzeuge** gewählten, sonst `node` in Ihrem `PATH`,
nie dem `.nvmrc` eines Projekts.

Der CSS-Server zeichnet vor jede Farbe ein kleines Farbfeld. Klicken Sie auf das Farbfeld, oder
führen Sie **LSP: Farbe wählen…** mit dem Cursor auf der Farbe aus, um eine andere zu wählen; siehe
[Farbauswahl](/docs/html-language-server#colour-picker) auf der HTML-Seite.

**JSON mit Kommentaren.** Diese Dateien erlauben Kommentare und nachgestellte Kommas:
`tsconfig.json` und `jsconfig.json` (und ihre Varianten `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, jede `.json`-Datei in einem Ordner `.vscode` sowie Dateien `*.jsonc`
und `*.code-workspace`. Andere `.json`-Dateien sind striktes JSON.

**package.json und tsconfig.json** werden gegen Schemas geprüft und vervollständigt, die
mit Editora mitgeliefert werden, daher funktionieren sie offline. Der JSON-Server markiert eine falsch geschriebene
Compiler-Option wie `"strictt"`, einen falschen Wert wie `"type": "modul"`
oder `"scripts"`, das kein Objekt ist, und vervollständigt und erklärt die Schlüssel und
Werte in `compilerOptions`. Das tsconfig-Schema deckt `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` und `jsconfig.*.json` ab.
Unbekannte Schlüssel auf oberster Ebene in `package.json` sind erlaubt, da Werkzeuge ihre eigenen hinzufügen.

![widget.css im Editor und das Fenster Struktur, das seine Regeln mit ihren Zeilen auflistet: :root, body, .widget, .count, .count.negative und .buttons button](/screenshots/docs/lang-css.png "Die Regeln eines Stylesheets im Fenster Struktur.")
