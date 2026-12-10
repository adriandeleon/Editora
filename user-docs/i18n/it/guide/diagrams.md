---
title: Diagrammi come codice
description: "Un'anteprima dal vivo a 3 modalità per i file Graphviz DOT e PlantUML, con esportazione in SVG, PNG o PDF."
source: 400da693859b
---

I file autonomi **Graphviz DOT** (`.dot` / `.gv`) e **PlantUML** (`.puml` /
`.plantuml`) hanno la stessa anteprima a 3 modalità (Editor / Diviso / Anteprima) di
Markdown e Mermaid.

Il rendering avviene fuori dal thread dell'interfaccia tramite le CLI esterne **`dot`** e **`plantuml`**.
Entrambe rasterizzano in PNG in modo nativo, quindi non serve un browser headless, e i risultati sono
messi in cache in base all'hash del sorgente, così un diagramma invariato non viene ridisegnato. Lo zoom ridimensiona
l'immagine.

![Un file Graphviz DOT in modalità Diviso: il sorgente a sinistra e il grafo disegnato a destra, con un cluster etichettato cache](/screenshots/features/diagrams.png "Un grafo DOT disegnato accanto al suo sorgente.")

PlantUML viene eseguito con `PLANTUML_SECURITY_PROFILE=SANDBOX`, quindi un diagramma non può
fare `!include` di file locali o URL. Esporta tu stesso quella variabile prima di avviare
Editora per scegliere un altro profilo. I renderer partono anche senza
variabili d'ambiente che sembrano segreti.

## Esportazione

Esporta un diagramma in **SVG**, **PNG** o **PDF** con `diagram.export` (anche nel
menu del clic destro dell'anteprima). *File: Stampa anteprima…*
(`preview.print`) lo stampa con un'[anteprima di stampa](/docs/print-pdf#print-preview).
Il PDF è dimensionato da Graphviz o PlantUML, quindi le impostazioni di pagina del PDF non si applicano
a esso, e i diagrammi stampati sono sempre chiari.

## Attivazione

È **attivo per impostazione predefinita** e si attiva da solo in base al rilevamento, quindi resta inerte finché lo
strumento non viene trovato. Installa con il tuo gestore di pacchetti, per esempio
`brew install graphviz plantuml`. L'interruttore e i due percorsi degli strumenti si trovano in
**Impostazioni → Diagrammi**. Sotto ogni percorso una riga **Rilevato** dice se lo
strumento c'è, per esempio *dot: trovato (/usr/bin/dot)* o *plantuml: non trovato*.
Editora non ha un installatore per questi strumenti, quindi per uno mancante compare un link **Come
installarlo** alla [pagina della funzione Diagrammi](/features/diagrams) invece di un
pulsante Installa….
I percorsi sono in grigio mentre l'anteprima è disattivata.

Per i diagrammi incorporati in Markdown, vedi [Mermaid](/docs/markdown#mermaid-diagrams).
