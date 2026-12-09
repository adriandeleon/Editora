---
title: CSV & TSV
description: "Regenbogen-Spalten, eine Feldanzeige und eine bearbeitbare CSV-Rastervorschau mit Sortieren, Filtern und Export, dazu Ausrichten/Verkleinern und Austausch mit Markdown-Tabellen."
source: 4d6de2faaad9
---

`.csv`- und `.tsv`-Dateien öffnen sich mit Werkzeugen wie in einer Tabellenkalkulation, aufbauend auf
einer richtigen CSV/TSV-Syntaxhervorhebung.

![people.csv in der CSV-Rastervorschau: eine Kopfzeile, sechs Zeilen mit Namen, Abteilungen und Gehältern, ein Filterfeld und die Zeilen- und Spaltenzahl](/screenshots/features/csv.png "Die CSV-Rastervorschau einer kleinen Datei.")

## Im Editor

- **Regenbogen-Spalten**: Jede Spalte hat ihre eigene Farbe (nach acht Farben beginnt es von vorn),
  sodass die Zeilen auf einen Blick fluchten. Standardmäßig eingeschaltet; umschalten unter **Einstellungen → Editor →
  CSV** oder mit *Ansicht: Regenbogen-CSV-Spalten umschalten*.
- **Feldanzeige**: Die Statusleiste zeigt *Feld N von M* für die Spalte des Cursors.
- **Ausrichten / Verkleinern**: *CSV: Spalten ausrichten* (`csv.align`) füllt die Felder mit Leerzeichen auf,
  damit die Trennzeichen in einem Editor mit fester Zeichenbreite bündig stehen; *CSV: Spalten verkleinern*
  (`csv.shrink`) entfernt diese Auffüllung wieder. Beides lässt sich umkehren und lässt Felder in Anführungszeichen
  unverändert.

## Das CSV-Raster

Das **CSV-Raster** zeigt die aktive Datei als Tabelle. Es ist kein Werkzeugfenster,
sondern die Vorschau der Datei, eingebettet in den Editor mit derselben Ansicht mit drei Modi
(Editor / Geteilt / Vorschau) wie Markdown. Den Modus wechseln Sie mit dem schwebenden
Umschalter oben rechts im Editor oder mit `view.togglePreview` und
`view.toggleSplitPreview`.

- Spaltenbreiten passend zum Inhalt, ein **Filterfeld**, **Sortieren nach Spalte** und
  Hervorhebung von Zeilen mit abweichender Feldzahl.
- **Bearbeitbare** Zellen und Überschriften, die direkt in die Datei zurückgeschrieben werden.
- Rechtsklick für **Als PDF exportieren / Drucken / Nach Excel (`.xlsx`) / Als ODF-Tabelle (`.ods`)**.

Die Aktionen des Rasters sind auch Befehle und wirken auf die fokussierte Zelle:

| Aktion | Befehl |
| --- | --- |
| Nach der Spalte der fokussierten Zelle sortieren, Kleinstes oder Größtes zuerst | `csv.sortAscending` / `csv.sortDescending` |
| Zurück zur Zeilenreihenfolge der Datei | `csv.clearSort` |
| Die fokussierte Spalte umbenennen (wie ein Doppelklick auf ihre Überschrift) | `csv.renameColumn` |
| Die erste Zeile als Spaltentitel lesen oder nicht | `csv.toggleHeaderRow` |
| Den Cursor des Editors auf den Text der fokussierten Zelle setzen | `csv.revealFocusedCell` |

Für CSV/TSV-Dateien ist es standardmäßig eingeschaltet (**Einstellungen → Editor → CSV** oder *Ansicht:
CSV-Rastervorschau umschalten*).

## Drucken und exportieren

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Die Tabelle drucken | `csv.print` | (Palette) |
| Die Tabelle als PDF exportieren | `csv.exportPdf` | (Palette) |
| Nach Excel (`.xlsx`) exportieren | `csv.exportExcel` | (Palette) |
| Als ODF-Tabelle (`.ods`) exportieren | `csv.exportOds` | (Palette) |

Dieselben vier Aktionen stehen im Rechtsklickmenü des Rasters, und *Datei: Vorschau
drucken…* / *Datei: Vorschau als PDF exportieren…* drucken oder exportieren bei einer CSV-Datei die
Tabelle.

Solange das Raster angezeigt wird, **geben alle vier aus, was das Raster zeigt**: nur die
Zeilen, die der Filter sichtbar lässt, in der angezeigten Sortierung und mit der Einstellung
*Erste Zeile ist eine Kopfzeile* des Rasters. Ist ein Filter aktiv, nennt die Statusleiste
die Zeilenzahl, damit ein Teilexport nicht für die ganze Datei gehalten wird. Im
Quelltextmodus, bei ausgeblendetem Raster, geben sie die **ganze Datei** aus, mit Zeile 1 als
Kopfzeile.

Eine gedruckte oder exportierte Tabelle, die höher als eine Seite ist, wird zwischen Zeilen geteilt und
wiederholt ihre Kopfzeile auf jeder Seite; eine Zelle, die höher als eine Seite ist, wird auf der
nächsten fortgesetzt, und eine sehr breite Tabelle wird passend verkleinert. Die Seiten sind immer hell.
Seitengröße, Ausrichtung, Ränder und Fußzeile legen Sie unter **Einstellungen → Editor →
Export & Druck** fest; siehe [Drucken & PDF-Export](/docs/print-pdf).

## Austausch mit Markdown-Tabellen

- *CSV: Als Markdown-Tabelle kopieren* (`csv.copyAsMarkdownTable`) kopiert die ganze Datei
  als GFM-Tabelle.
- Aus einer Markdown-Tabelle wandeln Sie nach CSV und zurück um (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) oder exportieren sie nach CSV, Excel oder ODF (siehe
  [Markdown, Mermaid & Vorschau](/docs/markdown#tables)).
