---
title: CSS & JSON
description: "De CSS- en JSON-taalservers uit vscode-langservers-extracted, geïnstalleerd met de HTML-server."
source: 51881141a9f8
---

CSS- en JSON-bestanden krijgen code-intelligentie van de CSS- en JSON-taalservers.
HTML, de taalserver ervan en het live voorbeeld staan op de pagina
[HTML](/docs/html).

## Taalservers

CSS- en JSON-bestanden gebruiken **vscode-css-language-server** en
**vscode-json-language-server**, twee van de servers die uit VS Code zijn gehaald en
samen met de HTML-server zijn gepubliceerd in het npm-pakket
**vscode-langservers-extracted**. Het zijn Node.js-programma's, dus ze hebben
**Node.js** nodig. Als taalservers uit staan, vraagt het eerste CSS-bestand dat een venster opent
**Code-intelligentie voor CSS inschakelen?**, met **Inschakelen** en **Niet nu**, net als
het [Python-aanbod](/docs/python#language-server).

Eén installatie levert de CSS-, JSON- en HTML-servers. **Installeren** op de banner,
**Installeren…** op de CSS-, JSON- of HTML-kaart in Instellingen → LSP,
**Installeren…** in Doctor of **Installeren: Taalserver…** zet vscode-langservers-extracted
**4.10.0** in Editora's eigen map; waar het terechtkomt, welke npm en Node.js het
gebruikt en hoe een oudere kopie wordt bijgewerkt, staat onder
[Installeren](/docs/html-language-server#installing-it) op de HTML-pagina. De CSS- en JSON-servers
draaien op dezelfde Node.js als de HTML-server: de versie die is gekozen op de
**Node.js**-kaart onder **Instellingen → Build-tools**, anders `node` op je `PATH`,
nooit de `.nvmrc` van een project.

De CSS-server tekent een klein kleurstaal voor elke kleur. Klik op het staal, of
voer **LSP: Kleur kiezen…** uit met de cursor op de kleur, om een andere te kiezen; zie
[Kleurkiezer](/docs/html-language-server#colour-picker) op de HTML-pagina.

**JSON met commentaar.** Deze bestanden staan commentaar en komma's aan het eind toe:
`tsconfig.json` en `jsconfig.json` (en hun `tsconfig.*.json`-varianten),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, elk `.json`-bestand in een `.vscode`-map, en `*.jsonc`-
en `*.code-workspace`-bestanden. Andere `.json`-bestanden zijn strikte JSON.

**package.json en tsconfig.json** worden gecontroleerd en aangevuld op basis van schema's
die met Editora worden meegeleverd, dus ze werken offline. De JSON-server markeert een verkeerd gespelde
compileroptie zoals `"strictt"`, een verkeerde waarde zoals `"type": "modul"`,
of `"scripts"` die geen object is, en vult de sleutels en waarden binnen
`compilerOptions` aan en legt ze uit. Het tsconfig-schema dekt `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` en `jsconfig.*.json`.
Onbekende sleutels op het hoogste niveau in `package.json` zijn toegestaan, omdat tools er hun eigen sleutels aan toevoegen.

![widget.css in de editor en het paneel Structuur met de regels en hun regelnummers: :root, body, .widget, .count, .count.negative en .buttons button](/screenshots/docs/lang-css.png "De regels van een stylesheet in het paneel Structuur.")
