---
title: CSV & TSV
description: "Colonne arcobaleno, l'indicazione del campo e un'anteprima Griglia CSV modificabile con ordinamento, filtro ed esportazione, più allineamento/compressione e interoperabilità con le tabelle Markdown."
source: 4d6de2faaad9
---

I file `.csv` e `.tsv` si aprono con strumenti in stile foglio di calcolo, oltre a una
vera evidenziazione della sintassi CSV/TSV.

![people.csv nell'anteprima Griglia CSV: una riga di intestazione, sei righe di nomi, reparti e stipendi, un campo filtro e il numero di righe e colonne](/screenshots/features/csv.png "L'anteprima Griglia CSV di un piccolo file.")

## Nell'editor

- **Colonne arcobaleno**: ogni colonna ha un colore diverso (il ciclo ricomincia ogni otto),
  così le righe si allineano a colpo d'occhio. Attive per impostazione predefinita; si attivano o disattivano in **Impostazioni → Editor →
  CSV** o con *Vista: Attiva/disattiva colonne CSV arcobaleno*.
- **Indicazione del campo**: la barra di stato mostra *Campo N di M* per la colonna del cursore.
- **Allinea / comprimi**: *CSV: Allinea colonne* (`csv.align`) riempie i campi di spazi
  in modo che i delimitatori si allineino in un editor a spaziatura fissa; *CSV: Comprimi colonne*
  (`csv.shrink`) rimuove quel riempimento. Entrambi sono reversibili e preservano i campi
  tra virgolette.

## La griglia CSV

La **Griglia CSV** mostra il file attivo come un foglio di calcolo. Non è una
finestra strumenti: è l'anteprima del file, incorporata nell'editor con la stessa vista a 3 modalità
(Editor / Diviso / Anteprima) di Markdown. Cambia modalità dal controllo
mobile in alto a destra nell'editor, oppure con `view.togglePreview` e
`view.toggleSplitPreview`.

- Larghezze delle colonne adattate al contenuto, una **casella filtro**, l'**ordinamento per colonna** e
  l'evidenziazione delle righe incoerenti.
- Celle e intestazioni **modificabili**, scritte direttamente nel file.
- Clic destro per **Esporta in PDF / Stampa / Excel (`.xlsx`) / ODF (`.ods`)**.

Anche le azioni della griglia sono comandi, e agiscono sulla cella attiva:

| Azione | Comando |
| --- | --- |
| Ordina per la colonna attiva, dal più piccolo o dal più grande | `csv.sortAscending` / `csv.sortDescending` |
| Torna all'ordine delle righe del file | `csv.clearSort` |
| Rinomina la colonna attiva (come un doppio clic sulla sua intestazione) | `csv.renameColumn` |
| Leggi o meno la prima riga come titoli delle colonne | `csv.toggleHeaderRow` |
| Sposta il cursore dell'editor sul testo della cella attiva | `csv.revealFocusedCell` |

È attiva per impostazione predefinita per i file CSV/TSV (**Impostazioni → Editor → CSV**, o *Vista:
Attiva/disattiva anteprima griglia CSV*).

## Stampa ed esportazione

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Stampa la tabella | `csv.print` | (palette) |
| Esporta la tabella in PDF | `csv.exportPdf` | (palette) |
| Esporta in Excel (`.xlsx`) | `csv.exportExcel` | (palette) |
| Esporta in un foglio di calcolo ODF (`.ods`) | `csv.exportOds` | (palette) |

Le stesse quattro azioni sono nel menu contestuale della griglia, e *File: Stampa
anteprima…* / *File: Esporta anteprima in PDF…* stampano o esportano la
tabella di un file CSV.

Mentre la griglia è visibile, tutte e quattro **producono ciò che mostra la griglia**: solo le
righe che il filtro lascia visibili, nell'ordinamento mostrato, con l'impostazione
*La prima riga è un'intestazione* della griglia. Quando un filtro è attivo la barra di stato indica
il numero di righe, così un'esportazione parziale non viene scambiata per l'intero file. Dalla
modalità sorgente, con la griglia nascosta, producono l'**intero file** con la riga 1 come
intestazione.

Una tabella stampata o esportata più alta di una pagina si divide tra le righe e
ripete l'intestazione su ogni pagina; una cella più alta di una pagina continua sulla
successiva, e una tabella molto larga viene compressa per starci. Le pagine sono sempre chiare.
Formato della pagina, orientamento, margini e piè di pagina si impostano in **Impostazioni → Editor →
Esportazione e stampa**; vedi [Stampa ed esportazione PDF](/docs/print-pdf).

## Interoperabilità con le tabelle Markdown

- *CSV: Copia come tabella Markdown* (`csv.copyAsMarkdownTable`) copia l'intero file
  come tabella GFM.
- Da una tabella Markdown, converti da e verso CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) oppure esportala in CSV, Excel o ODF (vedi
  [Markdown, Mermaid e anteprima](/docs/markdown#tables)).
