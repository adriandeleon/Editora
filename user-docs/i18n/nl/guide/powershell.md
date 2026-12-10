---
title: PowerShell
description: "Code-intelligentie en debuggen voor PowerShell met PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell krijgt code-intelligentie en debugging van PowerShell Editor Services
(PSES), de engine van de PowerShell-extensie van VS Code, die draait op `pwsh`
(PowerShell 7). Editora installeert geen van beide; zie
[PSES installeren](#installing-pses).

![shelf.ps1 in de editor, met zijn param-blok en de lijst met items, en het paneel Structuur met de functies Invoke-Checkout, ConvertTo-Quantity en Invoke-Restock](/screenshots/docs/lang-powershell.png "Een PowerShell-script en zijn overzicht in het paneel Structuur.")

## Taalserver

<a id="code-intelligence"></a>PSES is de [taalserver](/docs/lsp) van PowerShell: diagnostiek van
PSScriptAnalyzer (een alias in een script, een ongebruikte variabele), aanvulling,
hover, ga naar definitie, verwijzingen, hernoemen, opmaak, documentsymbolen en
vouwen. Een lege **Opdracht voor PowerShell-server** onder **Instellingen → LSP** start
PSES vanaf de plek waar de debugger hem vindt, op `pwsh`; stel een eigen opdracht in om
hem op een andere manier te starten.

## Uitvoeren

Een `.ps1`-script heeft een ▶ op zijn eerste regel. **Bestand uitvoeren** (`file.run`: `C-c r`
in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) voert het uit met
`pwsh -NoLogo -NoProfile -File`, in zijn map, met de argumenten die zijn ingesteld met
**Bestand: Uitvoeren met argumenten…**. Op Windows zonder `pwsh` voert de
`powershell` van Windows PowerShell het uit. Een module (`.psm1`) of databestand (`.psd1`) heeft geen ▶.

## Debuggen

**Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema,
F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) op een `.ps1` debugt het op PSES,
in zijn map, met zijn argumenten:

- **Breakpoints**, met voorwaarden, aantallen hits en logberichten, en
  **functiebreakpoints** op de naam van een commando.
- **Stappen**, de **aanroepstack** en **Variabelen** in de scopes van PowerShell:
  Auto, Local, Script en Global. **Waarde instellen** wijzigt een variabele.
- De **Debug-console** evalueert een expressie in het gestopte stackframe.
- **De uitvoer van het script** komt in de Debug-console terwijl het draait: de uitvoer,
  `Write-Host`, waarschuwingen (`WARNING:`), verbose- en debugberichten, en fouten,
  opgemaakt zoals de eigen console van PowerShell ze opmaakt.

Een **launch.json**-configuratie van het type `PowerShell` met `request: launch`
voert haar `script` uit, een bestand of een opdracht, met haar `args` en `cwd`, op dezelfde
manier. Koppelen aan een draaiende PowerShell wordt niet ondersteund.

PSES heeft in een debugsessie geen eigen console (die console heeft een echte
terminal nodig), dus het script draait verpakt: zijn streams worden samengevoegd en naar
de standaardfout van PSES geschreven, die de Debug-console toont. Een script dat
invoer leest met `Read-Host` krijgt niets.

## PSES installeren

Installeer [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell),
en de PowerShell-extensie van VS Code of de release-zip van PSES van
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora vindt `Start-EditorServices.ps1` van PSES:

- op het pad dat is ingesteld onder **Instellingen → Debugging → PowerShell**: het script, of
  de map waarin je de release hebt uitgepakt;
- anders in de eigen map van Editora, `plugins/dap/powershell` onder zijn instellingenmap
  (`~/.editora`): pak de release daar uit en er hoeft niets ingesteld te worden;
- anders in de PowerShell-extensie van VS Code (`ms-vscode.powershell`), de nieuwste.

De kaart **PowerShell** van **Instellingen → Debugging** zegt of hij is gevonden,
en **Doctor** heeft er een rij voor.
