---
title: EditorConfig
description: "Editora volgt het .editorconfig van een project voor inspringing, regeleinden, tekenset en correcties bij het opslaan."
source: ec6f2e534037
---

Editora leest het [`.editorconfig`](https://editorconfig.org) van een project, zodat je
bestanden de conventies van het project volgen zonder dat je per bestand hoeft te
prutsen. Het staat **standaard aan**; zet het aan of uit in **Instellingen → Editor →
Inspringing** of met *Beeld: EditorConfig-ondersteuning in-/uitschakelen*.

## Hoe de instellingen worden bepaald

Wanneer je een bestand opent, zoekt Editora het dichtstbijzijnde `.editorconfig` door de
mappenstructuur omhoog te lopen tot een bestand met `root = true`. Dichterbij gelegen mappen
winnen, dus een geneste configuratie overschrijft die van een bovenliggende map.

Een bestand op een [externe host](/docs/remote) volgt de `.editorconfig`-bestanden boven het
op die host. Elke map kost een of twee round trips, dus wat daar is gelezen, wordt een minuut
bewaard: een configuratie die op de host door iets anders is gewijzigd, bereikt de geopende
bestanden binnen die minuut, en een configuratie die je in Editora opslaat, bereikt ze meteen.

## Ondersteunde sleutels

| Sleutel | Effect |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | Inspringing met Tab en Enter, en de inspringing van [nieuwe bestanden uit sjablonen](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, behouden bij het opslaan |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, behouden bij het lezen en opslaan |
| `max_line_length` | Stelt de eerste liniaal in; `off` verbergt ze allemaal |
| `trim_trailing_whitespace` | Bij het opslaan inkorten |
| `insert_final_newline` | Bij het opslaan zorgen voor een afsluitend regeleinde |

De correcties bij het opslaan (inkorten, afsluitend regeleinde) en het behouden van de
codering worden toegepast wanneer het bestand wordt geschreven, zodat wat op schijf staat
overeenkomt met de configuratie.

Wanneer een `charset`-regel ervoor zorgt dat een opslagactie het bestand in een andere
codering schrijft, of de byte-order mark toevoegt of verwijdert, zegt de opslagmelding in de
statusbalk dat: ze noemt de oude codering, de nieuwe, en de `charset`-regel die de wijziging
veroorzaakte. Ze zegt het ook wanneer `insert_final_newline = false` afsluitende
regeleinden heeft weggelaten.

Een codering die je zelf kiest met *Buffer: Heropenen met codering…* of *Buffer: Opslaan met
codering…* wint van `charset`: Editora leest en schrijft dat bestand in jouw keuze, en
onthoudt die voor het bestand. Zie
[Bestandscoderingen](/docs/workspace#file-encodings).

### Linialen en max_line_length

Een `max_line_length` vervangt alleen de **eerste**
[liniaal](/docs/editing#whitespace-and-the-column-ruler), dus de andere blijven waar je ze
hebt gezet (zonder ingestelde linialen voegt het er een toe), en `max_line_length = off`
verbergt ze allemaal voor de bestanden waarvoor de regel geldt.

![Een bestand notes.txt in een map waarvan het .editorconfig max_line_length = 40 en end_of_line = crlf instelt voor tekstbestanden: de liniaal staat op kolom 40 en de statusbalk toont EditorConfig en CRLF](/screenshots/docs/editorconfig.png "Een max_line_length van 40 verplaatst de eerste liniaal naar kolom 40; de statusbalk toont dat het bestand een .editorconfig volgt, en zijn CRLF-regeleinden.")

## Bestanden met gemengde regeleinden

Een bestand dat meer dan één soort regeleinde gebruikt (bijvoorbeeld een CRLF-bestand met
een paar losse LF-regels), wordt in de statusbalk getoond als **Gemengd**, met het
overheersende regeleinde tussen haakjes: "Gemengd (LF)". Dit geldt met of zonder
`.editorconfig`.

- **Als je het opslaat zonder het te bewerken, wordt het bestand byte voor byte
  teruggeschreven.** Er wordt niets genormaliseerd.
- **Als je een bewerking opslaat**, krijgt elke regel het overheersende regeleinde. De
  statusbalk zegt dat, en de bytes die het bestand eerst had, worden vooraf gekopieerd naar
  `line-ending-originals/` in de [configuratiemap](/docs/configuration), die de laatste 30
  bewaart.
- Als het bestand ook **binaire gegevens** bevat, zou het herschrijven van de regeleinden
  die gegevens veranderen, dus vraagt het opslaan eerst om bevestiging (**Herschrijven en
  opslaan**).

## Shellscripts

Bash kan geen script met Windows-regeleinden (CRLF) uitvoeren, en een UTF-8-byte-order mark
(BOM) aan het begin van een script verbergt de `#!`-regel en wordt deel van de eerste
opdracht. Daarom gelden voor shellscripts twee speciale regels:

- **Een shellscript houdt LF en geen BOM.** In een shellbuffer worden een regel
  `end_of_line = crlf` (of `cr`) en een regel `charset = utf-8-bom` niet toegepast, niet
  bij het openen en niet bij het opslaan. Alle andere regels gelden wel. Nieuwe shellbestanden
  uit [sjablonen en Bestand: Nieuw bestand van type…](/docs/snippets-templates) worden ook
  met LF geschreven.
- **Een melding biedt aan een script met deze kenmerken te herstellen.** Wanneer een
  shellscript opent met CRLF-regeleinden of een BOM, zegt een balk boven de editor dat, met
  **Omzetten naar LF** (of **BOM verwijderen**) en **Laten zoals het is**. De actie zet de
  buffer om naar LF zonder BOM, en de volgende opslagactie schrijft dat weg. Over de melding
  wordt opnieuw beslist telkens wanneer het bestand wordt geladen, dus ze verdwijnt zodra het
  bestand is hersteld.

Andere bestanden met CRLF-regeleinden worden niet beïnvloed. Om een willekeurig bestand met de
hand om te zetten, gebruik je **Buffer: Regeleinden converteren (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Zonder .editorconfig

De inspringeenheid wordt normaal per bestand afgeleid. Je kunt die afdwingen met een globale
voorkeur **Inspringstijl** (Detecteren uit bestand / Spaties / Tabs) in **Instellingen → Editor →
Inspringing**, of
met de opdracht *Editor: Inspringstijl instellen…*. Als er een `.editorconfig` is, gaat zijn
`indent_style` voor op de globale voorkeur.

De opdracht *EditorConfig: Actief bestand openen* (`editorConfig.openActive`, ook het
EditorConfig-segment van de statusbalk) opent het `.editorconfig` dat voor het huidige bestand
geldt.
