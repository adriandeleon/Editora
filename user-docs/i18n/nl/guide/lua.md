---
title: Lua
description: "Code-intelligentie voor Lua met lua-language-server, en debuggen met Local Lua Debugger."
source: 887508a09ea9
---

Lua krijgt code-intelligentie van **lua-language-server** en debugging van
**Local Lua Debugger**, de debugger van de Local Lua Debugger-extensie van VS Code.

![shelf.lua in de editor en het paneel Structuur met de lokale functies item, checkout en parse_quantity, met de regel waarop elk begint](/screenshots/docs/lang-lua.png "Een Lua-script en zijn overzicht in het paneel Structuur.")

## Taalserver

<a id="code-intelligence"></a>`lua-language-server` is de [taalserver](/docs/lsp) van Lua: diagnostiek,
aanvulling, hover, ga naar definitie, verwijzingen, hernoemen en documentsymbolen.
Editora vindt hem op je `PATH`, of bij de opdracht die is ingesteld op de Lua-kaart van
**Instellingen → LSP**; **Installeren…** op de kaart downloadt de release ervan
voor je systeem naar je configuratiemap
(zie [Installeren met één klik](/docs/lsp#one-click-install)).

## Uitvoeren

Een Lua-bestand heeft geen ▶ en geen Bestand uitvoeren. Voer een script uit onder de debugger met
**Debuggen: Starten / Hervatten** (zie [Debuggen](#debugging)), of met `lua` in de
[Terminal](/docs/terminal).

## Debuggen

**Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema,
F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) op een `.lua`-script
debugt het, in zijn map, met de argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…**:

- **Breakpoints**, met voorwaarden.
- **Stappen** en de **aanroepstack**.
- **Variabelen**: de locals, upvalues en globals van het stackframe. **Waarde instellen**
  wijzigt een variabele.
- **Watches**, hovers en de Debug-console evalueren een expressie in het
  gestopte stackframe.
- Een fout die wordt opgeworpen, **stopt** het programma waar ze is opgeworpen.
- **De uitvoer van het script** verschijnt in de Debug-console.

Het script draait op de `lua` op je `PATH`; zonder die neemt Editora de
eerste van `lua5.4`, `lua5.3`, `luajit`, `lua5.2` en `lua5.1` die het vindt.

Een **launch.json**-configuratie van het type `lua-local` met `request: launch`
werkt ook, zoals in VS Code: haar `program` noemt de `lua`-interpreter en
het `file` dat moet draaien, met haar `args` en `cwd`. Local Lua Debugger start alleen
scripts, dus koppelen met `lua-local` wordt niet ondersteund.

## Local Lua Debugger installeren

Editora vindt `debugAdapter.js` van Local Lua Debugger:

- op het pad dat is ingesteld op de kaart **Lua (local-lua-debugger)** van
  **Instellingen → Debugging** (het bestand of zijn map);
- anders in de eigen installatie van Editora, die **Installeren…** op de kaart downloadt
  (Local Lua Debugger 0.3.3, gecontroleerd tegen zijn SHA-256);
- anders in de Local Lua Debugger-extensie van VS Code
  (`tomblind.local-lua-debugger-vscode`).

De debugger draait op **Node.js**, dat op je `PATH` moet staan. De schakelaar
**Lua-debugging inschakelen (local-lua-debugger)** op de kaart zet het debuggen van Lua uit en aan, en
[Doctor](/docs/doctor) heeft er een rij voor.
