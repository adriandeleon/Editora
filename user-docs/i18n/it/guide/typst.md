---
title: Typst
description: "Un'anteprima in tempo reale a 3 modalità per i file .typ, il language server tinymist, la modifica in stile Markdown e l'esportazione in PDF, PNG o SVG."
source: 0ba0bf5f600c
---

I file `.typ` autonomi ([Typst](https://typst.app)) hanno la stessa vista a 3 modalità
(Editor / Diviso / Anteprima) di Markdown, resa fuori dal thread dell'interfaccia dalla CLI esterna
**`typst`** come una pila **multipagina**, un'immagine per pagina.

L'ultima resa riuscita resta sullo schermo mentre modifichi, senza sfarfallio, e un
errore di compilazione mantiene le pagine visibili sotto un piccolo
banner. Lo zoom ridimensiona le pagine.

![Un file Typst in modalità Diviso: il sorgente a sinistra e la pagina resa a destra con un titolo centrato, un titolo numerato, il testo e una formula composta](/screenshots/features/typst.png "Un documento Typst in modalità Diviso.")

## Modifica

I file Typst hanno le comodità di modifica di Markdown:

- Invio continua un elenco `-` / `+` / `N.`.
- Selezionando del testo compare una **barra di formattazione** (grassetto `*`, enfasi `_`, raw `` ` ``,
  collegamento, punto elenco, titolo), con le azioni corrispondenti nel menu contestuale e nella palette
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Inserisci una tabella, un'immagine o un indice (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Gli snippet inclusi coprono figure, tabelle e altro.

Le azioni di modifica sono raggruppate in un unico sottomenu **Typst** nel menu contestuale
dell'editor. Esegui e Debug restano al livello principale del menu.

## Language server

L'intelligenza del codice viene dal language server **tinymist**. Editora può
installarlo per te: fai clic su **Installa** nel banner che compare quando apri un
file `.typ` senza di esso, usa **Installa…** accanto a esso in **Impostazioni → LSP**, o esegui
**Installa: language server…** (`install.languageServer`); vedi
[Installazione con un clic](/docs/lsp#one-click-install). Per installarlo tu stesso, usa
`brew install tinymist` o un binario dalle
[release di tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) nel
tuo `PATH`.

## Struttura e ripiegamento

Un file `.typ` **si ripiega e si struttura per sezioni**. I titoli (`=`, `==`, …) guidano
entrambi, così la finestra Struttura si legge come l'indice del documento stesso e
una sezione si comprime come un'unità. Il ripiegamento alle parentesi di `#align` / `#table` continua
a funzionare accanto, e un lungo listato incorporato si comprime al suo recinto ` ``` `,
che di solito è la cosa che più vuoi togliere di mezzo.

Le associazioni `#let` e `#show` entrano nella struttura nell'ordine del documento, ognuna annidata
sotto la sezione in cui è scritta (una sopra il primo titolo resta alla
radice), così anche un file modello fatto per lo più di associazioni ha una struttura.

Tre forme vengono escluse:

- **`#set`**, che configura il documento invece di definire qualcosa. Una
  serie di `#set page` / `#set text` finirebbe in cima alla maggior parte dei file.
- **Un `#let` rientrato**, dentro il corpo di una funzione, che dà un nome a qualcosa che non significa
  nulla fuori da esso.
- **Le forme di destrutturazione e `#show:`**, che non danno un nome a nulla a cui potresti saltare.

Il parser deve distinguere un marcatore di sezione da ogni altro `=` in un file Typst
(un'assegnazione in `#let x = 1`, un'uguaglianza in una formula, una riga di caratteri
`=`) e da qualsiasi cosa scritta dentro un blocco raw, un commento di riga o uno
dei commenti di blocco annidabili di Typst. Il ripiegamento e la struttura condividono un unico
parser, quindi le due viste non possono essere in disaccordo su dove inizia una sezione.

## Esportazione

Esporta il documento con `typst.export`: **PDF** (un unico file nativo), **PNG**
o **SVG** (anche `typst.exportPng` / `typst.exportSvg`). La stampa impagina le
pagine.

PNG e SVG scrivono un file per pagina. Un documento di **una pagina** viene scritto con
il nome che hai scelto (`report.png`); uno più lungo diventa una serie di file di pagina numerati
(`report-1.png`, `report-2.png`, …). Quando uno di quei file di pagina esiste già,
l'esportazione li elenca e chiede prima di sostituirli; annullando non si sostituisce
nulla.

Il PDF viene impaginato da Typst stesso, quindi formato della pagina, orientamento e margini
vengono dal documento (`#set page(…)`) e non dalle
[impostazioni di Esportazione e stampa](/docs/print-pdf#settings) di Editora.

## Attivazione

È **attivo per impostazione predefinita** e si attiva da solo quando lo rileva, quindi resta inerte finché la
CLI `typst` non viene trovata. Installala con il tuo gestore di pacchetti
(`brew install typst`, `cargo install typst-cli`) o con il pulsante **Installa…**
dell'app (`install.typstCli`). L'interruttore e il percorso dello strumento si trovano in **Impostazioni →
Typst**, con una riga **Rilevato** sotto il percorso, per esempio *typst: trovato
(/usr/local/bin/typst)* o *typst: non trovato* accanto al pulsante Installa….
