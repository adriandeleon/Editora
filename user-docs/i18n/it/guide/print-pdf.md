---
title: Stampa ed esportazione PDF
description: "Stampa o esporta qualsiasi file, una selezione, un'anteprima renderizzata, una tabella CSV, un'immagine o la Mappa del progetto, con anteprima di stampa e impostazioni di pagina."
source: 9285a07a9035
---

Editora stampa ed esporta in PDF in due forme: il **testo** di un file, come lo
vedi nell'editor, e l'**anteprima renderizzata** di un file che ne ha una
(Markdown, un diagramma, un albero di dati, una tabella CSV). Le pagine stampate e i PDF esportati
sono sempre chiari, qualunque tema usi l'editor.

![L'anteprima di stampa di un file Java: la prima pagina con numeri di riga e righe a capo, la navigazione tra le pagine che mostra Pagina 1 di 5 e i pulsanti Stampa e Chiudi](/screenshots/features/export-pdf-print.png "L'anteprima di stampa, chiara qualunque sia il tema dell'editor.")

## Comandi

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Stampa il testo del file corrente | `editor.print` | (palette) | CUA: Ctrl+P |
| Esporta in PDF il testo del file corrente | `editor.exportPdf` | (palette) | — |
| Stampa le righe selezionate | `editor.printSelection` | (palette) | — |
| Esporta in PDF le righe selezionate | `editor.exportSelectionPdf` | (palette) | — |
| Stampa l'anteprima renderizzata | `preview.print` | (palette) | — |
| Esporta in PDF l'anteprima renderizzata | `preview.exportPdf` | (palette) | — |
| Annulla un'esportazione PDF in corso | `file.cancelPdfExport` | (palette) | — |
| Apri l'ultimo file esportato | `file.openLastExport` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** riporta
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

**Stampa…** per il file corrente si trova nel menu **File**, ed **Esporta in PDF…**
in **File ▸ Esporta** insieme ai formati di esportazione dell'anteprima (la modalità UI semplice li tiene
entrambi direttamente nel suo menu File). Entrambi sono anche nel menu contestuale di una scheda e nel
menu contestuale dell'editor. Il menu contestuale dell'editor contiene anche **Stampa selezione…**
ed **Esporta selezione in PDF…**.

Nella palette i comandi dell'anteprima sono *File: Stampa anteprima…* e
*File: Esporta anteprima in PDF…*. Non sono disponibili quando il file
attivo non ha un'anteprima esportabile, quando un file JSON, YAML, TOML o XML
non viene analizzato correttamente, e per i file `.http`. Anche il menu contestuale dell'anteprima stessa
offre l'esportazione.

## Cosa viene stampato

- Il **testo sorgente** si stampa a spaziatura fissa con numeri di riga ed evidenziazione della sintassi
  (entrambi facoltativi). Una riga lunga va a capo su uno spazio, dove ce n'è uno; il PDF segna
  una riga andata a capo con `↪`.
- **Una selezione** stampa le righe selezionate, numerate come nel file.
- **Markdown** si stampa come documento formattato. Vedi
  [Esportazione Markdown](/docs/markdown#export-and-print) per ciò che contiene.
- **CSV e TSV** si stampano come tabella che si divide tra le righe e ripete la sua
  intestazione su ogni pagina. Vedi [CSV & TSV](/docs/csv#print-and-export).
- Le **schede immagine** stampano ed esportano l'immagine. Un'immagine larga ruota la pagina PDF
  in orizzontale, e una molto larga viene suddivisa su più pagine.
- Le **anteprime ad albero, a linea temporale e di riepilogo** (JSON, YAML, TOML, XML, pom e i
  file di configurazione decodificati) interrompono le pagine tra le righe. Un file OpenAPI produce la sua
  vista di documentazione quando è quella che l'anteprima mostra. Un albero si ferma a 4.000
  righe e la barra di stato lo segnala.
- I PDF di **Mermaid, Graphviz, PlantUML e Typst** sono prodotti da quegli strumenti,
  che scelgono da soli il formato della pagina.
- **La Mappa del progetto** stampa ed esporta l'intera mappa. Vedi
  [Stampare ed esportare la mappa](/docs/project-map-review#printing-and-exporting-the-map).

Una scheda senza testo, come il visualizzatore PDF o il visualizzatore esadecimale, non ha nulla da
stampare, e un documento vuoto segnala "Niente da stampare".

## Anteprima di stampa

La stampa apre prima l'**Anteprima di stampa**, e ciò che l'anteprima mostra è ciò che
viene stampato. Il foglio è disegnato alle dimensioni della carta con i suoi margini, e la finestra
indica la stampante, la carta e l'orientamento in uso.

- **Imposta pagina…** cambia carta, orientamento e margini; l'anteprima viene
  impaginata di nuovo per la nuova pagina. Se l'impaginazione cambia nella finestra di stampa
  di sistema, non viene stampato nulla finché non hai visto la nuova anteprima e scelto
  di nuovo **Stampa…**.
- **Zoom**: Adatta alla pagina, Adatta alla larghezza o 50–400%, con `Ctrl` + rotellina del mouse e
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Navigazione tra le pagine**: `Page Up` / `Page Down`, `Left` / `Right` e `Home` / `End`, oppure
  digita un numero di pagina nel campo della pagina.
- Un intervallo di pagine scelto nella finestra di stampa di sistema viene rispettato.
- Mentre il lavoro è in corso la finestra mostra "Stampa della pagina n di N…" con un pulsante
  **Annulla**.

L'anteprima blocca solo la finestra a cui appartiene, e mantiene dimensioni e zoom
per il resto della sessione. I collegamenti in un documento stampato mostrano il loro indirizzo,
dato che sulla carta non si può fare clic.

Senza una stampante installata, Stampa offre al suo posto **Esporta in PDF…**.

## Esportare in PDF

La finestra di salvataggio si apre accanto al documento (oppure, per un file senza cartella,
nell'ultima cartella di esportazione). Aggiunge l'estensione `.pdf` quando la ometti e chiede
prima di sostituire un file esistente. Lo stesso vale per le finestre di esportazione HTML, Word,
OpenDocument, foglio di calcolo e CSV.

La barra di stato mostra la pagina in scrittura. Una seconda esportazione avviata mentre un'altra
è in corso viene messa in coda, e la barra di stato indica quante la precedono. *File:
Annulla l’esportazione PDF* ferma l'esportazione in corso e quelle in coda dietro di essa. *File:
Apri l’ultimo file esportato* apre il file che la finestra ha esportato per ultimo: un PDF o una
pagina HTML in una scheda, un file Word, OpenDocument o foglio di calcolo nell'applicazione
con cui il sistema lo apre.

Un PDF esportato contiene:

- **Collegamenti cliccabili**: indirizzi web e di posta, e collegamenti `#heading` interni al
  documento.
- **Segnalibri** costruiti dai titoli del documento, per il pannello struttura del
  lettore.
- **Metadati**: un titolo, un autore e una data.

Un PDF aperto in una scheda si ricarica quando un'esportazione ne sostituisce il file.

## Impostazioni

**Impostazioni → Editor → Esportazione e stampa** contiene le opzioni di pagina. La stampa prende
carta, orientamento e margini da Imposta pagina, quindi molte di esse valgono
solo per i PDF.

| Impostazione | Si applica a |
| --- | --- |
| **Includi i numeri di riga** | Testo sorgente, stampato ed esportato |
| **Evidenziazione della sintassi** | Testo sorgente, stampato ed esportato |
| **Piè di pagina** (nome del documento e "Pagina n di N") | Testo sorgente, Markdown e tabelle CSV, stampati ed esportati |
| **Dimensione pagina PDF** (Letter o A4) | PDF che Editora impagina da sé: testo sorgente, Markdown, tabelle CSV, immagini e anteprime ad albero |
| **Orientamento del PDF** (Verticale o Orizzontale) | PDF di testo sorgente, Markdown e tabelle CSV |
| **Margini del PDF** (Normali, Stretti 0,5 in, Larghi 1 in) | PDF di testo sorgente, Markdown e tabelle CSV |
| **Dimensione del carattere del codice nel PDF** (7–12 pt) | PDF di testo sorgente |

- La **Dimensione pagina PDF** di una nuova installazione segue la carta della regione:
  Letter dove è il formato di uso comune, A4 altrove.
- I PDF di immagini e alberi orientano ogni pagina per adattarla all'immagine e mantengono il proprio
  margine, quindi orientamento e margini non si applicano a loro, e non hanno
  piè di pagina.
- I PDF di Mermaid, Graphviz, PlantUML e Typst sono dimensionati dai loro strumenti e ignorano
  queste impostazioni.

Le tre caselle di controllo sono anche comandi della palette (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), e
`editor.setPdfPageSize` sceglie il formato della pagina.
