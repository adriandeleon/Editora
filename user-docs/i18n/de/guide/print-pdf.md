---
title: Drucken & PDF-Export
description: "Drucken oder exportieren Sie jede Datei, eine Auswahl, eine gerenderte Vorschau, eine CSV-Tabelle, ein Bild oder die Projektkarte, mit Druckvorschau und Seiteneinstellungen."
source: 9285a07a9035
---

Editora druckt und exportiert als PDF in zwei Formen: den **Text** einer Datei, so wie Sie
ihn im Editor sehen, und die **gerenderte Vorschau** einer Datei, die eine hat
(Markdown, ein Diagramm, ein Datenbaum, eine CSV-Tabelle). Gedruckte Seiten und exportierte PDFs
sind immer hell, egal welches Design der Editor verwendet.

![Die Druckvorschau einer Java-Datei: die erste Seite mit Zeilennummern und umbrochenen Zeilen, die Seitennavigation mit Seite 1 von 5 und die Schaltflächen Drucken und Schließen](/screenshots/features/export-pdf-print.png "Die Druckvorschau, hell bei jedem Editor-Design.")

## Befehle

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Den Text der aktuellen Datei drucken | `editor.print` | (Palette) | CUA: Ctrl+P |
| Den Text der aktuellen Datei als PDF exportieren | `editor.exportPdf` | (Palette) | — |
| Die ausgewählten Zeilen drucken | `editor.printSelection` | (Palette) | — |
| Die ausgewählten Zeilen als PDF exportieren | `editor.exportSelectionPdf` | (Palette) | — |
| Die gerenderte Vorschau drucken | `preview.print` | (Palette) | — |
| Die gerenderte Vorschau als PDF exportieren | `preview.exportPdf` | (Palette) | — |
| Einen laufenden PDF-Export abbrechen | `file.cancelPdfExport` | (Palette) | — |
| Die zuletzt exportierte Datei öffnen | `file.openLastExport` | (Palette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Emacs-Tastenbelegung; **Andere Tastenbelegungen** nennt
die Tastenkürzel, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA vergeben (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

**Drucken…** für die aktuelle Datei steht im Menü **Datei**, und **Als PDF exportieren…**
unter **Datei ▸ Exportieren** bei den Exportformaten der Vorschau (der einfache UI-Modus behält
beide direkt in seinem Menü Datei). Beide stehen auch im Rechtsklickmenü eines Tabs und im
Rechtsklickmenü des Editors. Das Rechtsklickmenü des Editors hat außerdem **Auswahl drucken…**
und **Auswahl als PDF exportieren…**.

In der Palette heißen die Vorschaubefehle *Datei: Vorschau drucken…* und
*Datei: Vorschau als PDF exportieren…*. Sie sind nicht verfügbar, wenn die aktive
Datei keine exportierbare Vorschau hat, wenn sich eine JSON-, YAML-, TOML- oder XML-Datei
nicht parsen lässt, und für `.http`-Dateien. Das eigene Rechtsklickmenü einer Vorschau bietet
den Export ebenfalls an.

## Was gedruckt wird

- **Quelltext** wird in fester Zeichenbreite mit Zeilennummern und Syntaxhervorhebung gedruckt
  (beides optional). Eine lange Zeile wird an einem Leerzeichen umbrochen, wo es eines gibt; das PDF kennzeichnet
  eine umbrochene Zeile mit `↪`.
- **Eine Auswahl** druckt die ausgewählten Zeilen, nummeriert wie in der Datei.
- **Markdown** wird als formatiertes Dokument gedruckt. Was es enthält, steht unter
  [Markdown-Export](/docs/markdown#export-and-print).
- **CSV und TSV** werden als Tabelle gedruckt, die zwischen Zeilen geteilt wird und ihre
  Kopfzeile auf jeder Seite wiederholt. Siehe [CSV & TSV](/docs/csv#print-and-export).
- **Bild-Tabs** drucken und exportieren das Bild. Ein breites Bild dreht die PDF-Seite ins
  Querformat, und ein sehr breites wird über mehrere Seiten gekachelt.
- **Baum-, Zeitleisten- und Übersichtsvorschauen** (JSON, YAML, TOML, XML, poms und die
  dekodierten Konfigurationsdateien) brechen Seiten zwischen Zeilen um. Eine OpenAPI-Datei gibt ihre
  Dokumentationsansicht aus, wenn die Vorschau diese zeigt. Ein Baum endet nach 4.000
  Zeilen, und die Statusleiste weist darauf hin.
- **Mermaid-, Graphviz-, PlantUML- und Typst**-PDFs erzeugen diese Werkzeuge selbst,
  und sie wählen auch die Seitengröße.
- **Die Projektkarte** druckt und exportiert die ganze Karte. Siehe
  [Die Karte drucken und exportieren](/docs/project-map-review#printing-and-exporting-the-map).

Ein Tab ohne Text, etwa der PDF-Viewer oder der Hex-Viewer, hat nichts zu
drucken, und ein leeres Dokument meldet „Nichts zu drucken“.

## Druckvorschau

Drucken öffnet zuerst die **Druckvorschau**, und was die Vorschau zeigt, wird gedruckt.
Das Blatt wird in Papiergröße mit seinen Rändern gezeichnet, und das Fenster
nennt den Drucker, das Papier und die verwendete Ausrichtung.

- **Seite einrichten…** ändert Papier, Ausrichtung und Ränder; die Vorschau wird
  für die neue Seite neu gesetzt. Ändert sich das Layout im Druckdialog des
  Systems, wird nichts gedruckt, bis Sie die neue Vorschau gesehen und erneut
  **Drucken…** gewählt haben.
- **Zoom**: Ganze Seite, Seitenbreite oder 50–400 %, mit `Ctrl` + Mausrad und
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Blättern**: `Page Up` / `Page Down`, `Left` / `Right` und `Home` / `End`, oder
  tippen Sie eine Seitenzahl in das Seitenfeld.
- Ein im Druckdialog des Systems gewählter Seitenbereich wird beachtet.
- Während der Auftrag läuft, zeigt das Fenster „Seite n von N wird gedruckt…“ mit einer Schaltfläche
  **Abbrechen**.

Die Vorschau sperrt nur das Fenster, zu dem sie gehört, und sie behält ihre Größe und ihren Zoom
für den Rest der Sitzung. Links in einem gedruckten Dokument zeigen ihre Adresse,
da man auf Papier nicht klicken kann.

Ist kein Drucker installiert, bietet Drucken stattdessen **Als PDF exportieren…** an.

## Als PDF exportieren

Der Speichern-Dialog öffnet sich neben dem Dokument (oder, bei einer Datei ohne Ordner, im
zuletzt verwendeten Exportordner). Er ergänzt die Endung `.pdf`, wenn Sie sie weglassen, und fragt
nach, bevor er eine vorhandene Datei ersetzt. Dasselbe gilt für die Exportdialoge für HTML, Word,
OpenDocument, Tabellen und CSV.

Die Statusleiste zeigt die Seite, die gerade geschrieben wird. Ein zweiter Export, der während eines laufenden
gestartet wird, kommt in eine Warteschlange, und die Statusleiste sagt, wie viele vor ihm liegen. *Datei:
PDF-Export abbrechen* stoppt den laufenden Export und alle dahinter wartenden. *Datei:
Zuletzt exportierte Datei öffnen* öffnet die Datei, die das Fenster zuletzt exportiert hat: ein PDF oder eine
HTML-Seite in einem Tab, eine Word-, OpenDocument- oder Tabellendatei in der Anwendung,
mit der Ihr System sie öffnet.

Ein exportiertes PDF enthält:

- **Anklickbare Links**: Web- und E-Mail-Adressen sowie `#heading`-Links innerhalb des
  Dokuments.
- **Lesezeichen**, erzeugt aus den Überschriften des Dokuments, für die Gliederungsleiste des
  PDF-Readers.
- **Metadaten**: einen Titel, einen Ersteller und ein Datum.

Ein PDF, das in einem Tab geöffnet ist, wird neu geladen, wenn ein Export seine Datei ersetzt.

## Einstellungen

**Einstellungen → Editor → Export & Druck** enthält die Seitenoptionen. Beim Drucken kommen
Papier, Ausrichtung und Ränder aus „Seite einrichten“, daher gelten mehrere davon
nur für PDF.

| Einstellung | Gilt für |
| --- | --- |
| **Zeilennummern einschließen** | Quelltext, gedruckt und exportiert |
| **Syntaxhervorhebung** | Quelltext, gedruckt und exportiert |
| **Fußzeile** (Dokumentname und „Seite n von N“) | Quelltext, Markdown und CSV-Tabellen, gedruckt und exportiert |
| **PDF-Seitengröße** (Letter oder A4) | PDFs, die Editora selbst setzt: Quelltext, Markdown, CSV-Tabellen, Bilder und Baumvorschauen |
| **PDF-Ausrichtung** (Hochformat oder Querformat) | PDFs aus Quelltext, Markdown und CSV-Tabellen |
| **PDF-Seitenränder** (Normal, Schmal 0,5 Zoll, Breit 1 Zoll) | PDFs aus Quelltext, Markdown und CSV-Tabellen |
| **PDF-Schriftgröße für Code** (7–12 pt) | Quelltext-PDFs |

- Die **PDF-Seitengröße** einer frischen Installation folgt dem Papier der Region:
  Letter, wo das die übliche Größe ist, sonst A4.
- Bild- und Baum-PDFs drehen jede Seite passend zum Bild und behalten ihren eigenen
  Rand, daher gelten Ausrichtung und Ränder für sie nicht, und sie haben keine
  Fußzeile.
- Mermaid-, Graphviz-, PlantUML- und Typst-PDFs erhalten ihre Größe von ihren Werkzeugen und ignorieren
  diese Einstellungen.

Die drei Kontrollkästchen sind auch Befehle in der Palette (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), und
`editor.setPdfPageSize` wählt die Seitengröße.
