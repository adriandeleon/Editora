---
title: CSV & TSV
description: "Regenboogkolommen, een veldaanduiding en een bewerkbaar CSV-rastervoorbeeld met sorteren, filteren en exporteren, plus uitlijnen/samenpersen en uitwisseling met Markdown-tabellen."
source: 4d6de2faaad9
---

`.csv`- en `.tsv`-bestanden openen met hulpmiddelen in spreadsheetstijl, bovenop
nette syntaxiskleuring voor CSV/TSV.

![people.csv in het CSV-rastervoorbeeld: een koprij, zes rijen met namen, afdelingen en salarissen, een filterveld en het aantal rijen en kolommen](/screenshots/features/csv.png "Het CSV-rastervoorbeeld van een klein bestand.")

## In de editor

- **Regenboogkolommen**: elke kolom krijgt een eigen kleur (die na acht kolommen
  weer van voren af aan begint), zodat je rijen in één oogopslag naast elkaar
  ziet. Standaard aan; zet het aan of uit in **Instellingen → Editor → CSV** of
  met *Beeld: CSV-regenboogkolommen in-/uitschakelen*.
- **Veldaanduiding**: de statusbalk toont *Veld N van M* voor de kolom van de cursor.
- **Uitlijnen / samenpersen**: *CSV: Kolommen uitlijnen* (`csv.align`) vult velden
  aan met spaties zodat de scheidingstekens in een monospace-editor onder elkaar
  staan; *CSV: Kolommen samenpersen* (`csv.shrink`) haalt die opvulling weer weg.
  Beide zijn omkeerbaar en laten velden tussen aanhalingstekens intact.

## Het CSV-raster

Het **CSV-raster** toont het actieve bestand als spreadsheet. Het is geen
toolvenster: het is het voorbeeld van het bestand, ingebed in de editor met
dezelfde weergave in drie standen (Editor / Gesplitst / Voorbeeld) als Markdown.
Wissel van stand met de zwevende knop rechtsboven in de editor, of met
`view.togglePreview` en
`view.toggleSplitPreview`.

- Kolombreedtes die bij de inhoud passen, een **filterveld**, **sorteren per
  kolom** en markering van inconsistente rijen.
- **Bewerkbare** cellen en kolomkoppen, direct teruggeschreven naar het bestand.
- Klik met de rechtermuisknop voor **Exporteren naar PDF / Afdrukken / Excel (`.xlsx`) / ODF (`.ods`)**.

De acties van het raster zijn ook opdrachten, en werken op de cel met focus:

| Actie | Opdracht |
| --- | --- |
| Sorteren op de kolom met focus, kleinste of grootste eerst | `csv.sortAscending` / `csv.sortDescending` |
| Terug naar de rijvolgorde van het bestand | `csv.clearSort` |
| De naam van de kolom met focus wijzigen (zoals een dubbelklik op de kolomkop) | `csv.renameColumn` |
| De eerste rij wel of niet als kolomtitels lezen | `csv.toggleHeaderRow` |
| De cursor van de editor naar de tekst van de cel met focus verplaatsen | `csv.revealFocusedCell` |

Het staat standaard aan voor CSV-/TSV-bestanden (**Instellingen → Editor → CSV**,
of *Beeld: CSV-rastervoorbeeld in-/uitschakelen*).

## Afdrukken en exporteren

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| De tabel afdrukken | `csv.print` | (palet) |
| De tabel exporteren naar PDF | `csv.exportPdf` | (palet) |
| Exporteren naar Excel (`.xlsx`) | `csv.exportExcel` | (palet) |
| Exporteren naar een ODF-spreadsheet (`.ods`) | `csv.exportOds` | (palet) |

Dezelfde vier acties staan in het rechtermuisknopmenu van het raster, en
*Bestand: Weergegeven voorbeeld afdrukken…* / *Bestand: Voorbeeld exporteren naar PDF…*
drukken de tabel van een CSV-bestand af of exporteren die.

Zolang het raster zichtbaar is, geven alle vier **uit wat het raster toont**:
alleen de rijen die het filter zichtbaar laat, in de getoonde sorteervolgorde,
met de rasterinstelling *Eerste rij is een koprij*. Wanneer er een filter actief
is, toont de statusbalk het aantal rijen, zodat je een gedeeltelijke export niet
aanziet voor het hele bestand. Vanuit de bronweergave, met het raster verborgen,
geven ze het **hele bestand** uit met rij 1 als koprij.

Een afgedrukte of geëxporteerde tabel die hoger is dan een pagina, wordt tussen
rijen gesplitst en herhaalt zijn koprij op elke pagina; een cel die hoger is dan
een pagina, loopt door op de volgende, en een heel brede tabel wordt
samengedrukt zodat hij past. Pagina's zijn altijd licht. Paginaformaat,
afdrukstand, marges en de voettekst stel je in bij **Instellingen → Editor →
Exporteren en afdrukken**; zie [Afdrukken en PDF-export](/docs/print-pdf).

## Uitwisseling met Markdown-tabellen

- *CSV: Kopiëren als Markdown-tabel* (`csv.copyAsMarkdownTable`) kopieert het hele bestand
  als GFM-tabel.
- Zet een Markdown-tabel om naar en van CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) of exporteer hem naar CSV, Excel of ODF (zie de
  [Markdown-gids](/docs/markdown#tables)).
