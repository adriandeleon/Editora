---
title: Externe tools
description: "Definieer je eigen CLI-opdrachten en voer ze uit op het huidige bestand of de huidige buffer, met macro's, invoer via stdin en flexibele uitvoer."
source: 9aa8961caeef
---

Definieer je eigen opdrachtregeltools in **Instellingen → Externe tools** en voer ze
uit op het huidige bestand of de huidige buffer, zoals in IntelliJ. Het is standaard beschikbaar (de
lijst is leeg totdat je er een toevoegt) en uit in de **Eenvoudige UI-modus**.

De pagina toont links je tools en rechts de velden van de geselecteerde tool:
**Naam**, **Opdracht** (met **Bladeren…**), **Argumenten**, **Werkmap**
(met **Bladeren…**; leeg betekent de map van het bestand), **Standaardinvoer**,
**Uitvoer**, en een schakelaar **Ingeschakeld**. Wijzigingen gelden zodra je ze maakt:
een veld wanneer je op Enter drukt, het verlaat of Instellingen sluit, en de lijsten en
de schakelaar meteen. Er is geen knop Opslaan. **Verwijderen** vraagt eerst
om bevestiging (“naam” verwijderen?), met Annuleren als standaard, en haalt de sneltoets van de tool weg. Als je een
tool hernoemt, houdt hij zijn sneltoets. Een naam die dezelfde opdracht zou opleveren als die van een andere
tool, wordt geweigerd.

![Instellingen op de pagina Externe tools met één tool, Prettier: Opdracht npx, Argumenten prettier --write $FilePath$, een lege werkmap, Standaardinvoer Geen, Uitvoer In console tonen en Ingeschakeld aan, met daaronder de lijst met macro's](/screenshots/docs/settings-external-tools.png "Een tool die Prettier uitvoert op het huidige bestand.")

## Macro's

De opdracht en argumenten van een tool vullen `$Name$`-macro's in vanuit het actieve bestand:

| Macro | Waarde |
| --- | --- |
| `$FilePath$` | Volledig pad van het bestand |
| `$FileDir$` | De map van het bestand |
| `$FileName$` | De bestandsnaam |
| `$FileNameWithoutExtension$` | De bestandsnaam zonder extensie |
| `$SelectedText$` | De huidige selectie |
| `$LineNumber$` / `$ColumnNumber$` | Cursorpositie |
| `$ProjectFileDir$` | De hoofdmap van het project |

## Invoer en uitvoer

Een tool kan de **selectie** of de **hele buffer** naar de stdin van de opdracht
sturen. Daarna kiest hij wat er met de uitvoer gebeurt:

- tonen in een alleen-lezen **console**-toolvenster,
- **de selectie vervangen**,
- **de hele buffer vervangen** (ongedaan te maken), of
- **invoegen bij de cursor**.

Daarmee kun je zowel "een opdracht uitvoeren en de uitvoer lezen" als teksttransformaties met
filters zoals `jq`, `sort` of `sed`.

**Selectie vervangen** vervangt de tekst die geselecteerd was toen de tool
startte, waar de cursor of selectie ook naartoe is verplaatst tegen de tijd dat hij klaar is.
In een [groot bestand zonder ongedaan maken](/docs/undo-history#files-without-undo) wordt de
tekst van het bestand in Lokale geschiedenis opgeslagen voordat de uitvoer van een tool er iets
van vervangt.

## Uitvoeren

Elke tool die je definieert, wordt een eigen opdracht in het palet (te koppelen aan een toets in
[Instellingen → Sneltoetsenschema's](/docs/keymaps)). Er is ook **Externe tools: Uitvoeren…**
(`externalTool.run`, een kiezer) en **Laatste opnieuw uitvoeren** (`externalTool.rerunLast`).
Tools draaien buiten de UI-thread, een tool die na 2 minuten nog draait, wordt gestopt,
en console-uitvoer verschijnt in het
toolvenster Externe tools (`tool.externalTools`). Een tool die naar de
console schrijft, opent die bij de start, met een draaiend wieltje totdat de tool stopt; bij een
tool die in de editor schrijft, draait in plaats daarvan het wieltje in de kop van Externe tools.
Op een bestand in een [externe map](/docs/remote) draait een tool op de host van dat bestand,
via dezelfde SSH-verbinding: `$FilePath$`, `$FileDir$` en `$ProjectFileDir$`
zijn de paden van de host, en een **Werkmap** die je instelt, is een map op de
host. Hiervoor moet *Opdrachten op de externe host uitvoeren* aan staan; staat het uit, dan meldt de
statusregel dat en wordt er niets uitgevoerd.
Hetzelfde geldt voor een lokaal project waarvan de tools
[in een container](/docs/remote#tools-in-a-container) of
[in WSL](/docs/remote#tools-in-wsl-windows) draaien: een tool draait daar, met de paden van die
container of distributie, dus een tool die een programma op deze
machine opent (`open`, `code`, `explorer.exe`), wordt daar niet gevonden. Totdat je
die container of distributie toestaat, of met de schakelaar uit, draaien tools hier.
