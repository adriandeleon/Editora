---
title: Typst
description: "Eine Live-Vorschau mit 3 Modi für .typ-Dateien, der Sprachserver tinymist, Bearbeiten wie in Markdown und Export als PDF, PNG oder SVG."
source: 0ba0bf5f600c
---

Eigenständige `.typ`-Dateien ([Typst](https://typst.app)) bekommen dieselbe Ansicht mit 3 Modi
(Editor / Geteilt / Vorschau) wie Markdown, im Hintergrund gerendert von der externen
**`typst`**-CLI als **mehrseitiger** Stapel, ein Bild pro Seite.

Das letzte gelungene Rendering bleibt beim Bearbeiten ohne Flackern auf dem Bildschirm, und ein
Kompilierfehler lässt die Seiten unter einem kleinen
Banner sichtbar. Zoomen ändert die Größe der Seiten.

![Eine Typst-Datei in der geteilten Ansicht: links der Quelltext und rechts die gerenderte Seite mit einem zentrierten Titel, einer nummerierten Überschrift, Fließtext und einer gesetzten Formel](/screenshots/features/typst.png "Ein Typst-Dokument in der geteilten Ansicht.")

## Bearbeiten

Typst-Dateien bekommen den Bedienkomfort von Markdown:

- Enter setzt eine Liste mit `-` / `+` / `N.` fort.
- Wenn Sie Text auswählen, erscheint eine **Formatleiste** (fett `*`, Betonung `_`, roh `` ` ``,
  Link, Aufzählung, Überschrift), mit passenden Aktionen im Kontextmenü und in der Palette
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Fügen Sie eine Tabelle, ein Bild oder ein Inhaltsverzeichnis ein (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Mitgelieferte Snippets decken Abbildungen, Tabellen und mehr ab.

Die Bearbeitungsaktionen sind im Kontextmenü des Editors in einem einzigen Untermenü **Typst**
zusammengefasst. Ausführen und Debuggen bleiben auf der obersten Ebene des Menüs.

## Sprachserver

Die Code-Intelligenz kommt vom Sprachserver **tinymist**. Editora kann
ihn für Sie installieren: Klicken Sie auf **Installieren** im Banner, das erscheint, wenn Sie eine
`.typ`-Datei ohne ihn öffnen, verwenden Sie **Installieren…** daneben unter **Einstellungen → LSP**, oder führen Sie
**Installieren: Sprachserver…** (`install.languageServer`) aus; siehe
[Installation mit einem Klick](/docs/lsp#one-click-install). Um ihn selbst zu installieren, verwenden Sie
`brew install tinymist` oder eine Binärdatei aus den
[Releases von tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) in
Ihrem `PATH`.

## Struktur und Falten

Eine `.typ`-Datei **lässt sich nach Abschnitten einklappen und gliedern**. Überschriften (`=`, `==`, …) steuern
beides, sodass sich das Fenster Struktur wie das eigene Inhaltsverzeichnis des Dokuments liest und
ein Abschnitt sich wie eines einklappt. Das Falten an Klammern von `#align` / `#table` funktioniert
weiterhin daneben, und ein langes eingebettetes Listing klappt an seinem ` ``` `-Zaun ein,
was meist das ist, was Sie am liebsten aus dem Weg haben.

Bindungen mit `#let` und `#show` kommen in Dokumentreihenfolge in die Gliederung, jede eingeordnet
unter dem Abschnitt, in dem sie steht (eine vor der ersten Überschrift bleibt auf der
obersten Ebene), sodass auch eine Vorlagendatei, die größtenteils aus Bindungen besteht, eine Gliederung hat.

Drei Formen bleiben außen vor:

- **`#set`**, das das Dokument konfiguriert, statt etwas zu definieren. Eine
  Folge von `#set page` / `#set text` stünde sonst in den meisten Dateien ganz oben.
- **Ein eingerücktes `#let`** in einem Funktionsrumpf, das etwas benennt, das außerhalb
  nichts bedeutet.
- **Destrukturierung und `#show:`-Formen**, die nichts benennen, wohin Sie springen könnten.

Der Parser muss eine Abschnittsmarke von jedem anderen `=` in einer Typst-Datei unterscheiden
(einer Zuweisung in `#let x = 1`, einer Gleichheit in Mathematik, einer Linie aus `=`-Zeichen)
und von allem, was in einem Roh-Block, einem Zeilenkommentar oder einem der
verschachtelbaren Blockkommentare von Typst steht. Falten und Gliederung teilen sich einen
Parser, daher können die beiden nie uneins sein, wo ein Abschnitt beginnt.

## Export

Exportieren Sie das Dokument mit `typst.export`: **PDF** (eine native einzelne Datei), **PNG**
oder **SVG** (auch `typst.exportPng` / `typst.exportSvg`). Beim Drucken werden die
Seiten paginiert.

PNG und SVG schreiben eine Datei pro Seite. Ein **einseitiges** Dokument wird unter
dem gewählten Namen geschrieben (`report.png`); ein längeres wird zu nummerierten Seitendateien
(`report-1.png`, `report-2.png`, …). Gibt es eine dieser Seitendateien schon,
listet der Export sie auf und fragt, bevor er sie ersetzt; Abbrechen ersetzt
nichts.

Das PDF wird von Typst selbst gesetzt, daher kommen Seitengröße, Ausrichtung und Ränder
aus dem Dokument (`#set page(…)`) und nicht aus den
[Einstellungen für Export & Druck](/docs/print-pdf#settings) von Editora.

## Aktivieren

Es ist **standardmäßig an** und schaltet sich über die Erkennung selbst frei, bleibt also untätig, bis die
`typst`-CLI gefunden wird. Installieren Sie sie mit Ihrem Paketmanager
(`brew install typst`, `cargo install typst-cli`) oder mit der Schaltfläche **Installieren…** in der App
(`install.typstCli`). Schalter und Werkzeugpfad stehen unter **Einstellungen →
Typst**, mit einer Zeile **Erkannt** unter dem Pfad, zum Beispiel *typst: gefunden
(/usr/local/bin/typst)* oder *typst: nicht gefunden* neben der Schaltfläche Installieren….
