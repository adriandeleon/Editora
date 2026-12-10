---
title: Diagrammen als code
description: "Een live voorbeeld met drie modi voor Graphviz DOT- en PlantUML-bestanden, met export naar SVG, PNG of PDF."
source: 400da693859b
---

Losse **Graphviz DOT**-bestanden (`.dot` / `.gv`) en **PlantUML**-bestanden (`.puml` /
`.plantuml`) krijgen hetzelfde voorbeeld met drie modi (Editor / Gesplitst / Voorbeeld) als
Markdown en Mermaid.

Het renderen gebeurt buiten de UI-thread via de externe CLI's **`dot`** en **`plantuml`**.
Beide rasteren zelf naar PNG, dus er is geen headless browser nodig, en de resultaten worden
in de cache bewaard op basis van de hash van de bron, zodat een ongewijzigd diagram niet
opnieuw wordt gerenderd. Zoomen verandert de grootte van de afbeelding.

![Een Graphviz DOT-bestand in de modus Gesplitst: de bron links en de gerenderde graaf rechts, met een cluster met het label cache](/screenshots/features/diagrams.png "Een DOT-graaf gerenderd naast zijn bron.")

PlantUML draait met `PLANTUML_SECURITY_PROFILE=SANDBOX`, dus een diagram kan geen lokale
bestanden of URL's invoegen met `!include`. Exporteer die variabele zelf voordat je Editora start om een
ander profiel te kiezen. De renderers starten ook zonder omgevingsvariabelen die op geheimen
lijken.

## Exporteren

Exporteer een diagram naar **SVG**, **PNG** of **PDF** met `diagram.export` (ook in het
rechtsklikmenu van het voorbeeld). *Bestand: Weergegeven voorbeeld afdrukken…*
(`preview.print`) drukt het af met een [afdrukvoorbeeld](/docs/print-pdf#print-preview).
De PDF krijgt zijn formaat van Graphviz of PlantUML, dus de instellingen voor PDF-pagina's
gelden er niet voor, en afgedrukte diagrammen zijn altijd licht.

## Inschakelen

Het staat **standaard aan** en schakelt zichzelf in op basis van detectie, dus het blijft
inactief totdat de tool is gevonden. Installeer met je pakketbeheerder, bijvoorbeeld
`brew install graphviz plantuml`. De schakelaar en de twee toolpaden staan onder
**Instellingen → Diagrammen**. Onder elk pad zegt een regel **Gedetecteerd** of de tool
aanwezig is, bijvoorbeeld *dot: gevonden (/usr/bin/dot)* of *plantuml: niet gevonden*.
Editora heeft geen installatieprogramma voor deze tools, dus bij een ontbrekende tool staat
een link **Installatie-instructies** naar de [featurepagina Diagrammen](/features/diagrams) in
plaats van een knop Installeren….
De paden zijn grijs zolang het voorbeeld uit staat.

Voor diagrammen die in Markdown zijn ingebed, zie [Mermaid](/docs/markdown#mermaid-diagrams).
