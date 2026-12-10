---
title: Diagramme als Code
description: "Eine Live-Vorschau mit drei Modi für Graphviz-DOT- und PlantUML-Dateien, mit Export als SVG, PNG oder PDF."
source: 400da693859b
---

Eigenständige **Graphviz-DOT**-Dateien (`.dot` / `.gv`) und **PlantUML**-Dateien (`.puml` /
`.plantuml`) erhalten dieselbe Vorschau mit drei Modi (Editor / Geteilt / Vorschau) wie
Markdown und Mermaid.

Das Rendern läuft außerhalb des UI-Threads über die externen Kommandozeilenwerkzeuge **`dot`** und **`plantuml`**.
Beide rastern nativ zu PNG, daher gibt es keinen Headless-Browser, und die Ergebnisse werden
nach dem Hash der Quelle zwischengespeichert, sodass ein unverändertes Diagramm nicht neu gerendert wird. Zoomen ändert die Größe
des Bildes.

![Eine Graphviz-DOT-Datei im Modus Geteilt: links die Quelle, rechts der gerenderte Graph mit einem Cluster namens cache](/screenshots/features/diagrams.png "Ein DOT-Graph, gerendert neben seiner Quelle.")

PlantUML läuft mit `PLANTUML_SECURITY_PROFILE=SANDBOX`, sodass ein Diagramm weder lokale Dateien noch URLs per
`!include` einbinden kann. Exportieren Sie diese Variable selbst, bevor Sie
Editora starten, um ein anderes Profil zu wählen. Die Renderer starten außerdem ohne
Umgebungsvariablen, die nach Geheimnissen aussehen.

## Export

Exportieren Sie ein Diagramm als **SVG**, **PNG** oder **PDF** mit `diagram.export` (auch im
Kontextmenü der Vorschau). *Datei: Vorschau drucken…*
(`preview.print`) druckt es mit einer [Druckvorschau](/docs/print-pdf#print-preview).
Die Größe des PDFs bestimmt Graphviz oder PlantUML, daher gelten die PDF-Seiteneinstellungen nicht
dafür, und gedruckte Diagramme sind immer hell.

## Aktivieren

Die Funktion ist **standardmäßig an** und schaltet sich über die Erkennung selbst frei, sodass sie untätig bleibt, bis das
Werkzeug gefunden wird. Installieren Sie es mit Ihrem Paketmanager, zum Beispiel
`brew install graphviz plantuml`. Der Schalter und die beiden Werkzeugpfade liegen unter
**Einstellungen → Diagramme**. Unter jedem Pfad sagt eine Zeile **Erkannt**, ob das
Werkzeug vorhanden ist, zum Beispiel *dot: gefunden (/usr/bin/dot)* oder *plantuml: nicht gefunden*.
Editora hat für diese Werkzeuge kein Installationsprogramm, daher zeigt ein fehlendes Werkzeug statt einer
Schaltfläche Installieren… einen Link **So installieren Sie es** zur [Funktionsseite zu Diagrammen](/features/diagrams).
Die Pfade sind abgeblendet, solange die Vorschau ausgeschaltet ist.

Für in Markdown eingebettete Diagramme siehe [Mermaid](/docs/markdown#mermaid-diagrams).
