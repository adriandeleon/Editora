---
title: Markdown, Mermaid e anteprima
description: "L'anteprima Markdown in tempo reale, i comandi di formattazione, i collegamenti wiki, il lint, la matematica LaTeX, Mermaid e l'esportazione in PDF, HTML, Word o OpenDocument."
source: f4bb37411445
---

Editora rende il Markdown in modo nativo (senza browser incorporato) e in più dà ai file Markdown
una serie completa di aiuti alla scrittura. I file che terminano in `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` e `.qmd` si aprono tutti come Markdown.

Questa pagina descrive l'[anteprima](#live-preview), la [modifica](#editing),
le [tabelle](#tables), la [formattazione](#formatting),
il [completamento e la navigazione](#completion-and-navigation),
i [collegamenti, i collegamenti wiki e i collegamenti in entrata](#links-wiki-links-and-backlinks),
il [lint](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
l'[esportazione](#export-and-print) e le [impostazioni](#settings).

## Anteprima in tempo reale

I file Markdown hanno una vista a 3 modalità in stile IntelliJ, scelta da un controllo flottante in
alto a destra dell'editor:

- **Editor**: solo il sorgente.
- **Diviso**: il sorgente a sinistra, l'anteprima a destra.
- **Anteprima**: solo la pagina resa.

![Un file Markdown in modalità Diviso: il sorgente a sinistra e l'anteprima resa a destra con un titolo, un elenco di attività, una tabella e un blocco di codice, e il controllo Editor / Diviso / Anteprima in alto a destra](/screenshots/docs/markdown-preview.png "Modalità Diviso: il sorgente a sinistra, l'anteprima in tempo reale a destra.")

Un file si apre nella vista in cui è stato mostrato l'ultima volta. Un file senza vista ricordata,
e un nuovo buffer Markdown senza titolo, si aprono nella vista predefinita impostata in
**Impostazioni → Markdown** (*Apri i file Markdown in*, Editor per impostazione predefinita).

In Diviso i due riquadri restano sullo stesso blocco mentre scorri l'uno o l'altro (disattivalo
con *Vista: Attiva/disattiva la sincronizzazione dello scorrimento dell’anteprima Markdown*), e il blocco che
contiene il cursore è segnato nell'anteprima. Passare ad Anteprima apre la pagina nel
punto in cui stavi scrivendo. Lo zoom e la posizione del divisore di Diviso sono
ricordati per ogni file.

L'anteprima è costruita da CommonMark + GFM e punta a somigliare a GitHub: vere
caselle degli elenchi di attività, codice inline in pillole, titoli sottolineati, tabelle e immagini
(locali e remote, compresi i badge SVG; vedi [Immagini remote](#remote-images)).
Si aggiorna in tempo reale mentre scrivi, segue
il tema attivo o il proprio interruttore chiaro/scuro, e ricorda la sua modalità per ogni file.
Una modifica ricostruisce solo il blocco che tocca, e un documento lungo viene costruito una
porzione alla volta.

Oltre a GFM rende anche:

- Il **front matter YAML**, come tabella in cima. *Nascondi il front matter
  nell’anteprima* lo omette, anche dalle stampe.
- Gli **avvisi di GitHub**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` e
  `[!CAUTION]` come riquadri colorati e con titolo.
- Le **note a piè di pagina**, numerate e collegate in entrambe le direzioni, comprese le note inline
  (`^[…]`).
- Gli **shortcode emoji** (`:rocket:`), il testo `==highlight==`, `^superscript^`,
  `~subscript~` e `++inserted++`. Una singola coppia di tilde attaccata alla parola
  che la precede è un pedice (`H~2~O`); staccata, `~struck~` è
  barrato, come `~~struck~~`.
- Gli **elenchi di definizioni** e le **ancore dei titoli**.
- La **matematica LaTeX** (vedi [Matematica LaTeX](#latex-math)) e i diagrammi **Mermaid** (vedi
  [Diagrammi Mermaid](#mermaid-diagrams)).
- **Un sottoinsieme sicuro di HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` e
  `align="center"`.

I blocchi di codice mostrano il loro linguaggio e scorrono in orizzontale anziché andare a capo, come
le tabelle larghe. Punta un blocco di codice delimitato o indentato e compare un pulsante di copia
nel suo angolo in alto a destra, accanto al linguaggio: un clic copia il codice del
blocco, e un segno di spunta conferma che ha funzionato. Un blocco ```` ```console ```` o ```` ```shell-session ```` viene mostrato come una sessione
di terminale: il prompt (`$ `, `# `, `user@host:~$ `, `(venv) $ `) è attenuato, il
comando che segue è evidenziato come shell, e le righe che ha stampato restano semplici. Un'immagine mancante mostra il suo testo alternativo, e un'immagine locale che cambia
su disco viene ricaricata. Un documento vuoto dice *Ancora niente da mostrare*. La
finestra strumenti Struttura mostra lo schema dei titoli `#`…`######` del documento per una
navigazione rapida.

Un file Markdown più lungo di 2 milioni di caratteri che si è anche aperto in
[modalità file grandi](/docs/troubleshooting#performance) è troppo perché l'anteprima segua ogni
modifica: una striscia lo dice, e il suo pulsante **Aggiorna** (`preview.refresh`) lo
rende di nuovo. Fino a 2 milioni di caratteri l'anteprima resta in tempo reale, anche in modalità
file grandi (un'immagine `data:` incollata può rendere una riga abbastanza lunga da arrivarci).

L'anteprima limita le celle delle tabelle e l'annidamento dei blocchi e degli elementi inline. Il testo annidato oltre il
limite viene mostrato come testo semplice. Una tabella oltre il **limite delle tabelle** (una tabella di 2,3 MB
lo raggiunge) viene segnalata nell'anteprima invece di lasciarla vuota.

### Lavorare nell'anteprima

Fai zoom con il controllo `−` / `+` o con Ctrl+rotellina. In modalità Anteprima, **Space** /
**PageDown** e **Backspace** / **PageUp** scorrono la pagina. Il pulsante
chiaro/scuro dell'anteprima passa dal seguire il tema dell'app all'altro tema, poi al
tema dell'app fissato, poi di nuovo a seguirlo.

Un **collegamento nell'anteprima è cliccabile** e mostra il cursore a mano. I collegamenti `http`, `https`
e `mailto` si aprono nel browser o nel client di posta del sistema; un collegamento relativo o
`file:` si apre dentro Editora quando punta a un file del progetto o della
cartella del documento; i collegamenti `#heading`, `other.md#heading`, di riferimento e wiki saltano
alla loro destinazione (vedi [Seguire i collegamenti](#following-links)). Ogni altro collegamento viene
rifiutato con un messaggio di stato. Il clic destro su un collegamento non lo apre mai.

- Le **caselle delle attività** si possono cliccare per spuntare o togliere la spunta all'elemento nel sorgente.
- **Un'immagine o un diagramma** si apre ingrandito con un clic, con **Ingrandisci** nel
  menu del clic destro, o con Enter o Space quando ha il focus della tastiera. Esc
  lo chiude.
- **Tab** si sposta tra i collegamenti e le immagini della pagina.
- **Trova** cerca nel testo reso quando è mostrata solo l'anteprima, con le
  stesse opzioni dell'editor per maiuscole/minuscole, parola intera e regex.
- **Andare al sorgente**: fai doppio clic accanto al testo di un blocco (o
  Ctrl/Cmd+doppio clic in qualsiasi punto), oppure scegli **Vai alla riga sorgente** dal
  menu del clic destro, e il cursore dell'editor si posiziona sulla riga da cui proviene il blocco.

Mentre è mostrata solo l'anteprima, i comandi di modifica vengono rifiutati con un messaggio
di stato invece di cambiare il sorgente nascosto; passa a Editor o Diviso per modificare.

### Selezionare e copiare

Il testo nell'anteprima si seleziona come il testo di un documento: trascinamento, doppio clic su una parola,
triplo clic su un blocco, Shift-clic, Shift+frecce e Seleziona tutto funzionano attraverso
paragrafi, titoli, elenchi, tabelle, blocchi di codice e avvisi. Copia mette negli appunti sia il testo
semplice sia l'HTML formattato, così incollando in un elaboratore di testi o in una
mail la formattazione resta.

Il menu del clic destro offre **Copia** (quando c'è una selezione), **Copia tutto**,
**Seleziona tutto**, **Vai alla riga sorgente**, **Ingrandisci** (su un'immagine), **Copia
indirizzo del link** (su un collegamento), **Copia blocco di codice** (su un blocco di codice) e **Copia come
HTML**, poi le esportazioni e **Stampa…**.

| Azione | Comando |
| --- | --- |
| Copia la selezione, o l'intera pagina resa come testo formattato | `preview.copy` |
| Copia la pagina resa come markup HTML | `preview.copyHtml` |
| Copia tutto il testo reso | `preview.copyAll` |
| Copia il blocco di codice o il collegamento in cui inizia la selezione | `preview.copyCode` / `preview.copyLink` |
| Mostra a grandezza piena l'immagine o il diagramma in cui si trova la selezione | `preview.enlarge` |
| Sposta il cursore dell'editor al sorgente della selezione | `preview.goToSource` |

### Anteprima a lato o in una scheda

L'anteprima può anche stare in una scheda tutta sua:

| Azione | Comando |
| --- | --- |
| Apri una scheda di anteprima nel gruppo di editor successivo | `view.markdownPreviewToSide` |
| Apri una scheda di anteprima in questo gruppo di editor | `view.markdownPreviewTab` |
| Blocca la scheda di anteprima sul suo file, o lasciala di nuovo seguire | `view.toggleMarkdownPreviewLock` |

Una scheda di anteprima segue il file Markdown attivo (la sua intestazione dice *Segue*)
finché non la blocchi sul file che mostra (*Bloccata*). *Markdown: apri anteprima a
lato* si trova anche nel menu **Visualizza**.

### Immagini remote

**Carica le immagini remote nell’anteprima** in Impostazioni → Markdown sceglie cosa
succede alle immagini dal web:

- **Sempre** le carica.
- **Chiedi per ogni documento** (il valore predefinito) non scarica nulla quando un documento
  si apre; una barra in cima all'anteprima dice che il documento ha immagini remote
  e offre **Carica**. Un README di un repository che hai appena clonato non può scaricare
  un'immagine di tracciamento nel momento in cui lo visualizzi in anteprima.
- **Mai** mostra il loro testo alternativo e non scarica nulla.

*Markdown: Imposta il caricamento delle immagini remote…* sceglie una delle tre, e *Vista: Attiva/disattiva
immagini remote nell’anteprima Markdown* alterna tra Sempre e Mai.

## La barra di formattazione

Seleziona del testo in un file Markdown e sopra la selezione compare una piccola barra di formattazione
con grassetto, corsivo, barrato, codice inline, collegamento, elenchi puntati,
numerati e di attività, citazione, inserisci tabella e un selettore del livello di titolo.
La barra mostra il livello di titolo corrente e quali stili sono attivi, e i suoi
tooltip nominano la combinazione di tasti di ogni comando quando la mappatura ne ha una. Le stesse
azioni sono comandi con le combinazioni del `markdown-mode` di Emacs:

![Un file Markdown con tre parole selezionate e sopra di esse la barra di formattazione: grassetto, corsivo, barrato, codice, collegamento, elenchi puntati, numerati e di attività, citazione, tabella e un selettore del livello di titolo che indica Normale](/screenshots/docs/markdown-format-bar.png "Seleziona del testo e sopra compare la barra di formattazione.")

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Grassetto / corsivo / barrato / codice | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Elenco puntato | `markdown.bulletList` | `C-c C-s u` |
| Inserisci collegamento | `markdown.link` | `C-c C-a l` |
| Alza / abbassa il livello del titolo | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Apri il collegamento sotto il cursore | `markdown.openLink` | `C-c C-o` |
| Riallinea la tabella | `markdown.reflowTable` | `C-c C-s t` |

Senza selezione, grassetto e corsivo agiscono sulla parola sotto il cursore. La continuazione
di elenchi e citazioni avviene automaticamente con Enter. Ctrl/Cmd-clic apre un collegamento.
La barra di formattazione si può disattivare in **Impostazioni → Markdown → Modifica** (o con
`markdown.toggleFormatBar`).

Puoi anche inserire un **indice** (`markdown.toc`) e un **elenco di attività**
(`markdown.taskList`, `C-c C-s k`).

## Modifica

### Comandi di modifica

Si trovano nella palette e nel sottomenu **Markdown** del menu del clic destro
dell'editor. I comandi Markdown lasciano il cursore dov'era invece di
selezionare ciò che hanno cambiato, e con più cursori li riducono a uno e
lo dicono.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Attiva o disattiva un elenco numerato | `markdown.orderedList` | (palette) |
| Attiva o disattiva una citazione | `markdown.blockquote` | (palette) |
| Racchiudi le righe in un blocco di codice delimitato, o togli il blocco | `markdown.codeFence` | (palette) |
| Spunta o togli la spunta agli elementi di attività | `markdown.toggleTaskDone` | (palette) |
| Rinumera in sequenza un elenco ordinato | `markdown.renumberList` | (palette) |
| Inserisci un riferimento a una nota a piè di pagina e la sua definizione | `markdown.insertFootnote` | (palette) |
| Inserisci la data di oggi (YYYY-MM-DD) | `markdown.insertDate` | (palette) |
| Inserisci una linea orizzontale | `markdown.insertHorizontalRule` | (palette) |
| Scegli un'immagine, copiala nella cartella delle risorse e collegala | `markdown.insertImage` | (palette) |
| Incolla HTML o celle di un foglio di calcolo come Markdown | `markdown.pasteAsMarkdown` | (palette) |

Un comando di titolo su una riga di elenco o di citazione mette il titolo dopo il marcatore,
e alzare il livello di un H1 lo lascia H1.

### Elenchi, citazioni e digitazione

- **Tab** / **Shift-Tab** aumentano e riducono il rientro di un elemento di elenco insieme ai suoi
  figli.
- **Enter** continua un elenco o una citazione; su un elemento annidato vuoto risale di un
  livello, e sull'ultima riga vuota di una tabella esce dalla tabella.
- Un elenco ordinato viene rinumerato dopo Enter, dopo lo spostamento di una riga, o dopo aver eliminato o
  tagliato e incollato elementi interi.
- `*` e `_` vengono digitati in coppia come i backtick, e digitare `*`, `_` o `~` su una
  selezione la racchiude.
- Con **Tipografia intelligente** attiva (Impostazioni → Markdown, disattivata per impostazione predefinita), le virgolette
  dritte, i doppi trattini e i tre punti diventano virgolette curve, lineette e
  puntini di sospensione mentre scrivi.
- Gli elenchi e le citazioni si comprimono come gli altri blocchi.

Il sorgente stesso ha uno stile: i titoli setext, le caselle delle attività spuntate e aperte,
il barrato, le citazioni, i marcatori di elenco, le barre verticali delle tabelle, gli URL nudi, il front matter e
l'HTML inline hanno ciascuno il proprio colore, e il codice delimitato è evidenziato secondo il suo
linguaggio. I blocchi shell si possono marcare con `sh`, `bash`, `zsh`, `shell` o
`shellscript`.

### Immagini e incolla

Incolla un'immagine dagli appunti, o trascina file di immagine su un buffer Markdown
salvato, e il file viene scritto nella cartella delle risorse del documento con il
collegamento `![](…)` inserito. La cartella (`assets` per impostazione predefinita, relativa al
documento) e il nome del file (`pasted-image`) si impostano in **Impostazioni → Markdown →
Modifica**, che può anche chiedere il testo alternativo a ogni incolla. Altrimenti, il
testo alternativo è il nome del file. Un'immagine trascinata da dentro la cartella del documento
stesso viene collegata dov'è invece di essere copiata.

Quando un documento viene salvato, un'immagine incollata o trascinata durante questa sessione che il
documento non menziona più viene spostata nel cestino (*Sposta nel cestino al salvataggio le immagini
incollate non usate*, attiva per impostazione predefinita).

Un incolla normale trasforma in Markdown l'HTML copiato che contiene una tabella, un collegamento, un elenco o un titolo;
*Markdown: Incolla come Markdown* fa lo stesso per qualsiasi HTML e per le
celle di un foglio di calcolo, comprese le celle unite, le tabelle annidate e gli elenchi di definizioni.
Quando gli appunti contengono sia un'immagine sia del testo, l'incolla inserisce il testo.
Trascinare un link web su un documento inserisce un collegamento.

### Conteggio delle parole e modalità macchina da scrivere

Per i file Markdown e di testo semplice la barra di stato mostra il **conteggio delle parole** e un
**tempo di lettura** stimato (a 200 parole al minuto), o quelli della selezione quando
ce n'è una. Disattivalo con *Mostra il conteggio delle parole nella barra di stato* in
**Impostazioni → Editor → Visualizzazione** (o con `view.toggleStatusBarWordCount`).

La **modalità macchina da scrivere** (`view.toggleTypewriterMode`, stessa pagina di impostazioni, disattivata per
impostazione predefinita) tiene la riga che stai scrivendo al centro della finestra.

## Tabelle

Le azioni di modifica del Markdown stanno in un unico sottomenu **Markdown** nel
menu del clic destro dell'editor, con il sottomenu Tabella annidato al suo interno.

Oltre al riallineamento della barra di formattazione, il sottomenu **Tabella** del clic destro (e la
palette) modifica la tabella sotto il cursore: **inserisci** una tabella
(`markdown.insertTable`), **aggiungi / elimina** righe e colonne
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), e Tab si sposta tra le celle con Enter che aggiunge una riga. Il
selettore delle dimensioni di *Tabella: Inserisci…* si apre al cursore e funziona da tastiera.
Le voci che richiedono una tabella sono disabilitate quando il cursore non è in una tabella, e un comando
di tabella che non può essere applicato dice perché.

![La richiesta Inserisci tabella su un file Markdown che chiede una dimensione in righe x colonne, con 3x3 compilato, e i pulsanti Annulla e OK](/screenshots/docs/markdown-insert-table.png "Tabella: Inserisci… chiede la dimensione e costruisce la tabella al cursore.")

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Inserisci una riga sopra | `markdown.tableAddRowAbove` | (palette) |
| Inserisci una colonna a sinistra | `markdown.tableAddColumnLeft` | (palette) |
| Sposta la riga su / giù | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (palette) |
| Sposta la colonna a sinistra / a destra | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (palette) |
| Ordina le righe secondo la colonna del cursore | `markdown.tableSortAscending` / `tableSortDescending` | (palette) |
| Allinea la colonna | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (palette) |
| Elimina l'intera tabella | `markdown.tableDelete` | (palette) |

L'ordinamento confronta i numeri per valore. I tasti delle tabelle lasciano stare i blocchi di codice, funzionano nelle
tabelle dentro una citazione e allineano le colonne di testo CJK.

Le tabelle interagiscono con CSV e fogli di calcolo:

- Converti **da e verso CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  delimitatore rilevato automaticamente, virgolette secondo RFC-4180).
- Esporta la tabella in un file **CSV**, **Excel (`.xlsx`)** o **ODF (`.ods`)**
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Vedi [CSV & TSV](/docs/csv) per modificare direttamente i file di dati.

## Formattazione

*Markdown: Formatta documento* (`markdown.formatDocument`) dà al documento una forma
coerente senza cambiare ciò che dice: marcatori e numerazione degli elenchi,
stile di enfasi e grassetto, titoli ATX, stile delle linee orizzontali, righe vuote attorno ai blocchi,
tabelle allineate e nessuno spazio finale. Codice, front matter e HTML restano
esattamente come sono scritti, e formattare un documento già formattato non cambia nulla.
*Markdown: Formatta selezione* (`markdown.formatSelection`) fa lo stesso per le
righe selezionate, o per la riga del cursore.

*Markdown: Aggiungi/aggiorna numeri dei titoli* (`markdown.numberHeadings`) scrive
i numeri di sezione (1., 1.1., …) nei titoli o li rinumera; un unico titolo di primo
livello è il titolo del documento e resta senza numero. *Markdown: Rimuovi numeri dei titoli*
(`markdown.removeHeadingNumbers`) li toglie di nuovo.

*Markdown: Inserisci/aggiorna sommario* (`markdown.toc`) inserisce un indice
al cursore, o rigenera il blocco `<!-- toc -->` esistente. I suoi
collegamenti si possono seguire come tutti gli altri. Impostazioni → Markdown → Modifica sceglie i
livelli di titolo che elenca, se omette il titolo del documento, se è
numerato e se viene aggiornato a ogni salvataggio.

## Completamento e navigazione

Il completamento nel Markdown offre, oltre alle parole del dizionario:

- **Percorsi relativi** dopo `](`.
- **Ancore dei titoli** dopo `#`, per questo documento o per un altro file
  (`guide.md#`).
- **Etichette di riferimento** dopo `[text][`.
- **Note wiki** dopo `[[`, e i loro titoli dopo `[[note#`.
- **Emoji** dopo `:`.
- **Linguaggi** dopo l'apertura di un blocco di codice, e **parole chiave Mermaid** dentro un
  blocco Mermaid.

I collegamenti nel popup di documentazione del completamento si possono seguire.

Il breadcrumb del file mostra il percorso dei titoli al cursore, e *Progetto: Vai a un
titolo Markdown…* (`project.gotoMarkdownHeading`) cerca tra i titoli di ogni
file Markdown del progetto e salta a quello che scegli.

## Collegamenti, collegamenti wiki e collegamenti in entrata

### Seguire i collegamenti

*Markdown: Apri collegamento* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd-clic nel
sorgente e un clic nell'anteprima seguono:

- I link web e di posta, nel browser o nel client di posta.
- I collegamenti relativi a file, dentro Editora.
- I collegamenti `#heading` all'interno del documento, i collegamenti `other.md#heading` verso un altro
  file, e i collegamenti di riferimento (`[text][label]`).
- I collegamenti wiki (vedi sotto).

Il salto viene registrato, quindi *Vai: Indietro* torna al collegamento. Le destinazioni dei collegamenti con
parentesi o scritte nella forma `<…>` vengono lette correttamente.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Modifica il testo e l'indirizzo del collegamento, o trasforma la selezione in un collegamento | `markdown.editLink` | (palette) |
| Sostituisci il collegamento con il suo testo | `markdown.removeLink` | (palette) |
| Trasforma un collegamento inline in un collegamento di riferimento | `markdown.linkToReference` | (palette) |
| Trasforma un collegamento di riferimento in un collegamento inline | `markdown.linkToInline` | (palette) |
| Trasforma un collegamento wiki in un collegamento Markdown, e viceversa | `markdown.convertWikiLink` | (palette) |

### Collegamenti wiki

`[[note]]`, `[[note|label]]`, `[[note#heading]]` e `![[image.png]]` sono collegamenti,
nell'anteprima e in ogni esportazione. Un nome trova:

1. Se contiene una cartella (`[[guides/setup]]`), quel percorso, relativo alla
   cartella del documento o altrimenti alla radice del progetto.
2. Altrimenti il file con quel nome accanto al documento, o altrimenti l'unico file con
   quel nome nel progetto. Due candidati rendono il collegamento ambiguo, e non
   porta da nessuna parte.

I nomi ignorano maiuscole e minuscole, e l'estensione di un file Markdown è facoltativa. I collegamenti wiki si possono
seguire dal sorgente e dall'anteprima, si completano dopo `[[`, vengono riscritti
quando una nota viene rinominata, e sono controllati dal lint (`LINK003`). Disattivali con
**Collegamenti wiki** in Impostazioni → Markdown (o con *Vista: Attiva/disattiva collegamenti wiki Markdown*).

### Collegamenti in entrata

La finestra strumenti **Collegamenti in entrata** (`markdown.showBacklinks`, o *Finestra strumenti:
Collegamenti in entrata*) elenca ogni collegamento nei file Markdown del progetto che punta al
file attivo, raggruppati per file.

![ideas.md aperto con sotto la finestra strumenti Collegamenti in entrata: 6 collegamenti a questo file, raggruppati sotto archive/old-plan.md e index.md, ciascuno con il suo numero di riga e il testo del collegamento](/screenshots/docs/markdown-backlinks.png "La finestra Collegamenti in entrata elenca ogni nota che rimanda a quella aperta.")

### Quando un file viene rinominato o spostato

Rinominare o spostare un file nel progetto propone di aggiornare i collegamenti Markdown che
puntano a esso, e i collegamenti relativi del documento spostato. I collegamenti inline e di riferimento,
i percorsi HTML `src` / `href` e i collegamenti wiki vengono tutti riscritti. *Aggiorna i collegamenti
quando un file viene rinominato o spostato* in Impostazioni → Markdown sceglie **Chiedi ogni volta**
(il valore predefinito), **Sempre** o **Mai**.

Editora tiene un indice dei collegamenti del progetto mentre è aperto, così l'aggiornamento
non rilegge ogni file. Un file che non è aperto riceve una voce nella Cronologia locale
(*Prima di un aggiornamento dei link*) prima di essere modificato, e un file aperto in un'altra finestra viene modificato tramite quella
finestra, come un unico passo di annullamento.

## Lint, matematica e aiuti alla scrittura

- **Lint**: un'ampia parte delle regole di markdownlint più tre regole
  proprie di Editora si presenta come sottolineature ondulate nel testo con messaggi al passaggio del mouse, **strisce sulla barra di scorrimento e
  sulla minimappa**, un conteggio dei problemi nella barra di stato e una finestra strumenti **Markdown Lint**.
  La **correzione automatica** (`markdownLint.fix`) corregge i problemi
  meccanici sicuri in un'unica modifica annullabile e riporta quanti ne ha corretti e quanti richiedono una
  modifica manuale. Disattiva le singole regole in *Impostazioni → Markdown →
  Linting* o con
  `markdownLint.toggleRule`, usa i commenti inline `<!-- markdownlint-disable -->`,
  o una configurazione markdownlint del progetto. Attivo per impostazione predefinita; attivalo o disattivalo con *Vista: attiva/disattiva
  Markdown Lint*.
- **Matematica LaTeX**: vedi [Matematica LaTeX](#latex-math) più sotto.
- **Incolla e trascinamento di immagini**: vedi [Immagini e incolla](#images-and-pasting).
- **Incolla intelligente di link**: incolla un URL su una selezione per racchiuderla come
  `[selection](url)`.
- **Modifica delle tabelle**: **Tab** / **Shift-Tab** si spostano tra le celle delle tabelle con barre verticali, e
  **Enter** sull'ultima riga aggiunge una riga, riallineando mentre procedi.

![lint.md con sottolineature ondulate sotto i suoi problemi voluti e sotto la finestra strumenti Markdown Lint: lint.md 18 problemi, poi righe come Ln 1:1 MD041 First line in a file should be a top-level heading e Ln 6:1 MD001 Heading levels should increment by one level at a time; la barra di stato conta 18 problemi di lint](/screenshots/docs/markdown-lint.png "Problemi di lint come sottolineature ondulate, un conteggio nella barra di stato e la finestra Markdown Lint con la regola dietro ciascuno.")

### Regole di lint

| Regola | Controlla | Regola | Controlla |
| --- | --- | --- | --- |
| MD001 | I livelli dei titoli aumentano di uno | MD031 | Codice delimitato circondato da righe vuote |
| MD003 | Stile dei titoli | MD032 | Elenchi circondati da righe vuote ✎ |
| MD004 | Stile dei marcatori degli elenchi non ordinati ✎ | MD033 | Niente HTML inline (disattivata) |
| MD005 | Rientro coerente degli elementi di elenco | MD034 | Niente URL o indirizzi e-mail nudi |
| MD007 | Rientro degli elenchi non ordinati annidati | MD035 | Stile delle linee orizzontali ✎ |
| MD009 | Spazi finali ✎ | MD036 | Niente enfasi usata come titolo |
| MD010 | Tabulazioni fisiche ✎ | MD037 | Niente spazi dentro i marcatori di enfasi ✎ |
| MD011 | Niente sintassi dei collegamenti invertita ✎ | MD038 | Niente spazi dentro gli span di codice ✎ |
| MD012 | Più righe vuote consecutive ✎ | MD039 | Niente spazi dentro il testo dei collegamenti ✎ |
| MD013 | Lunghezza delle righe (disattivata) | MD040 | Il codice delimitato deve specificare un linguaggio |
| MD018 | Nessuno spazio dopo il marcatore del titolo ✎ | MD041 | La prima riga deve essere un titolo di primo livello |
| MD019 | Più spazi dopo il marcatore del titolo ✎ | MD042 | Niente collegamenti vuoti |
| MD022 | Titoli circondati da righe vuote | MD045 | Le immagini hanno un testo alternativo |
| MD023 | I titoli iniziano a inizio riga ✎ | MD046 | Stile dei blocchi di codice |
| MD024 | Niente titoli duplicati (tra fratelli) | MD047 | Il file deve terminare con un solo a capo ✎ |
| MD025 | Un solo titolo di primo livello | MD048 | Stile dei delimitatori di codice |
| MD026 | Niente punteggiatura finale nei titoli ✎ | MD049 | Stile dell'enfasi ✎ |
| MD029 | Numerazione degli elenchi ordinati | MD050 | Stile del grassetto ✎ |
| MD030 | Spazi dopo i marcatori degli elenchi | MD051 | I frammenti dei collegamenti corrispondono a un titolo |
| LINK001 | Il file di un collegamento o di un'immagine relativi esiste | MD052 | I collegamenti di riferimento hanno una definizione |
| LINK002 | Il titolo di un collegamento esiste nell'altro file | MD053 | Le definizioni di riferimento sono usate ✎ |
| LINK003 | Un collegamento wiki porta a una nota | MD055 | Stile delle barre verticali delle tabelle |
| | | MD056 | Numero di colonne della tabella |
| | | MD058 | Tabelle circondate da righe vuote ✎ |

✎ indica le regole che la correzione automatica può sistemare. MD013 e MD033 sono disattivate finché non le
attivi. Le regole `LINK` sono proprie di Editora. Un `title:` nel front matter conta come
titolo di primo livello del documento, come in markdownlint. Il lint, e ogni correzione, lasciano
il codice (delimitato, indentato o annidato in elenchi e citazioni), i blocchi e i commenti HTML,
e il front matter YAML o TOML esattamente come sono scritti.

Ogni regola ha una **gravità** (Avviso per impostazione predefinita, oppure Errore o Suggerimento), impostata accanto
a essa in Impostazioni → Markdown → Linting o con **Markdown Lint: Imposta la gravità di una
regola…** (`markdownLint.setRuleSeverity`). **Correggi i problemi di lint al salvataggio** applica le correzioni
sicure ogni volta che un file Markdown viene salvato.

### Agire su un problema

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Vai al problema successivo / precedente | `markdownLint.next` / `markdownLint.previous` | (palette) |
| Correggi il problema al cursore | `markdownLint.fixAtCaret` | (palette) |
| Correggi i problemi nelle righe selezionate | `markdownLint.fixSelection` | (palette) |
| Disabilita la regola per questa riga (un commento `disable-next-line`) | `markdownLint.disableLine` | (palette) |
| Disabilita la regola per questo file (un commento `disable-file`) | `markdownLint.disableFile` | (palette) |
| Disabilita la regola nella configurazione markdownlint del progetto | `markdownLint.disableProject` | (palette) |
| Disattiva la regola nelle Impostazioni | `markdownLint.disableRule` | (palette) |
| Apri la documentazione markdownlint della regola | `markdownLint.ruleHelp` | (palette) |
| Esegui il lint di ogni file Markdown del progetto | `markdownLint.lintProject` | (palette) |
| Ripeti il lint del file attivo | `markdownLint.refresh` | (palette) |

Le stesse azioni si trovano nel menu del clic destro dell'editor su un problema e nella
finestra strumenti **Markdown Lint** (`tool.markdownLint`), che segue la scheda attiva,
mostra il nome del file, ha un pulsante **Correggi** e offre **Copia** nel menu di
ogni riga. **Markdown Lint: prima i più gravi** (`markdownLint.toggleBySeverity`) elenca gli errori
prima degli avvisi e dei suggerimenti. I comandi `Markdown Lint: … Selected Issue`
(correggi, copia, disabilita per la sua riga, file o progetto, apri la documentazione della regola) agiscono
sulla riga selezionata lì. *Lint Markdown: Analizza il progetto* elenca i risultati raggruppati per file. *Disabilita … per questo
progetto* propone di creare una configurazione quando il progetto non ne ha, e modifica allo stesso modo le configurazioni JSON,
YAML e `.markdownlint-cli2`. Con la minimappa visibile, la
striscia della barra di scorrimento si fa da parte, perché la minimappa porta gli stessi segni.

### Configurazione del progetto

Il `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` o `.markdownlint-cli2.yaml` più vicino,
cercato risalendo fino alla radice del progetto o di Git, viene letto come lo legge markdownlint:
commenti, YAML, alias e tag delle regole, `extends`, e le opzioni delle regole che
Editora implementa. Una regola che il progetto attiva prevale sulla disattivazione globale,
e la scheda Linting nelle Impostazioni dice quando una configurazione del progetto cambia l'elenco
delle regole. I file aperti vengono ricontrollati quando un file di configurazione cambia; fuori da un progetto la
modifica viene notata quando la finestra riprende il focus.

I commenti inline `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` e
`configure-file` vengono rispettati, nominando una regola con il suo codice o il suo alias.

### Matematica LaTeX

La matematica inline `$…$` e quella in blocco `$$…$$` vengono rese nell'anteprima (e in ogni esportazione)
tramite JLaTeXMath, con le regole sui delimitatori di GitHub così gli importi in dollari nel testo e
le variabili di shell come `$HOME/bin:$PATH` vengono lasciati stare. Anche i blocchi ```` ```math ````
e i delimitatori `\(…\)` / `\[…\]` funzionano, un blocco può occupare
più righe, e la matematica dentro il codice non viene mai presa per una formula. Le formule sono
disegnate per il tema chiaro o scuro proprio dell'anteprima. **Attiva per impostazione predefinita**; attivala o disattivala in
**Impostazioni → Markdown → Anteprima e PDF** (*Esegui il rendering della matematica LaTeX*) o con *Vista:
attiva/disattiva il rendering matematico* (`view.toggleMath`).

## Diagrammi Mermaid

Mermaid viene reso nel testo. Un blocco delimitato ` ```mermaid ` nel Markdown diventa un
diagramma nell'anteprima, e i file `.mmd` autonomi hanno la stessa anteprima a 3 modalità.
Dentro un blocco Mermaid il completamento offre le parole chiave di Mermaid, e i diagrammi sono
disegnati per il tema chiaro o scuro proprio dell'anteprima.

![Un file di flowchart Mermaid in modalità Diviso: il sorgente a sinistra e il flowchart reso a destra, con un nodo di decisione che si dirama in sì e no](/screenshots/features/mermaid.png "Un flowchart Mermaid reso nell'anteprima.")

Mermaid è **attivo per impostazione predefinita**, e si abilita da solo quando viene rilevato, quindi resta inerte finché
non viene trovato il comando `mmdc` (mermaid-cli). Installalo con
`npm i -g @mermaid-js/mermaid-cli` (richiede Node.js) o con il pulsante
**Installa…** nell'app in **Impostazioni → Mermaid** (`install.mermaidSupport`). La
stessa pagina contiene l'interruttore e i due percorsi degli strumenti: un percorso `mmdc` vuoto risolve
`mmdc` dal tuo `PATH`, e un percorso `maid` vuoto (il linter facoltativo) lo esegue
come `npx -y @probelabs/maid`. Installa maid con `npm i -g @probelabs/maid`.
Con quel valore predefinito, Editora trova maid dai suoi file e non esegue mai `npx` per chiedere,
perché `npx` scaricherebbe un pacchetto mancante. Cerca un'installazione globale
(accanto al Node.js impostato nelle Impostazioni, al `node` del tuo `PATH`, o al tuo prefisso
npm), un `maid` nel tuo `PATH` che sia quel pacchetto, e la cache di `npx`.
Un percorso `maid` scelto da te viene eseguito per controllarlo. Sotto ogni percorso una riga **Rilevato**
dice se lo strumento c'è, per esempio
*mmdc: found (/usr/local/bin/mmdc)* o
*maid: found (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Senza
maid, i file Mermaid non passano per il lint; i diagrammi vengono comunque resi. Editora tiene quella
risposta finché un percorso non cambia, quindi dopo aver installato uno strumento in un terminale premi
**Ricontrolla**.

`mmdc` pilota un Chrome headless. Se il rendering fallisce con *"Could not find
Chrome"*, installalo una volta con
`npx puppeteer browsers install chrome-headless-shell`; il programma di installazione nell'app
lo fa per te.

Il rendering usa `mmdc` ed è messo in cache per ogni diagramma; i file `.mmd` hanno il lint in tempo reale
che sottolinea gli errori con messaggi precisi di riga e colonna. Esporta un diagramma
in SVG, PNG o PDF con `mermaid.export`.

## Anteprima in tempo reale HTML

L'anteprima in tempo reale dei file HTML, che apre una pagina nel browser e la ricarica
mentre modifichi, è descritta nella pagina [HTML](/docs/html-live-preview).

## Esportazione e stampa

Esporta il codice in un PDF con evidenziazione della sintassi, o l'anteprima Markdown / Mermaid in un
PDF riccamente formattato con titoli, elenchi, tabelle, blocchi di codice e immagini come
testo vettoriale nativo. Nella palette sono *File: Esporta in PDF…* per il
testo sorgente e *File: Esporta anteprima in PDF…* per il documento formattato, con
*File: Stampa…* e *File: Stampa anteprima…* accanto. Puoi anche
esportare l'anteprima di un file Markdown in un **file `.html` autonomo** con *File:
Esporta anteprima in HTML…*, che apre il risultato in una nuova scheda, oppure in **MS Word
(`.docx`)** e **OpenDocument Text (`.odt`)** con *File: Esporta anteprima in
Word (.docx)…* e *File: Esporta anteprima in OpenDocument (.odt)…*. Sono tutti
nel menu **File ▸ Esporta**. Titoli, stili, elenchi, tabelle, codice, matematica,
diagrammi Mermaid e immagini vengono tutti mantenuti. Oppure stampa l'uno o l'altro, con prima un'anteprima
pagina per pagina (ciò che vedi in anteprima è ciò che viene stampato). PDF e stampe
hanno sempre il tema chiaro, e tutto l'output viene generato fuori dal thread dell'interfaccia.

Il titolo del documento, nella pagina HTML e nei file Word e OpenDocument, è
il `title:` del front matter, altrimenti il primo titolo, altrimenti il nome del file. Gli avvisi
sono colorati e con titolo e gli elenchi di definizioni rientrati allo stesso modo in PDF, Word e
OpenDocument, e un collegamento wiki viene scritto come collegamento.

**La pagina HTML esportata** è autosufficiente: porta con sé il suo foglio di stile, incorpora
le immagini locali del documento (*Incorpora le immagini locali nell’HTML esportato*; le immagini dal
web restano collegamenti), evidenzia i blocchi di codice (*Evidenzia il codice nell’HTML esportato*),
disegna la matematica come immagini e i diagrammi Mermaid quando la CLI di Mermaid è disponibile, e
dà a ogni titolo un'ancora. Segue la preferenza chiara o scura del lettore,
evidenziazione del codice compresa, e vieta gli script. Entrambe le impostazioni sono in
**Impostazioni → Markdown → Esportazione HTML** e sono attive per impostazione predefinita.

I **documenti Word** hanno veri stili di titolo, elenchi numerati e puntati, l'allineamento
delle tabelle, immagini inline, collegamenti `#heading` funzionanti e un titolo del documento.
Anche i file **OpenDocument** hanno l'allineamento delle tabelle. In entrambi, un a capo semplice viene
scritto come spazio, così i paragrafi si ridistribuiscono.

Un PDF o una stampa di Markdown contiene:

- **Tabelle** con grassetto, codice e collegamenti mantenuti nelle celle, il loro allineamento
  delle colonne, colonne dimensionate sul contenuto, e la riga di intestazione ripetuta su
  ogni pagina.
- **Elenchi di attività** con le loro caselle, e il testo `~~strikethrough~~` barrato.
- **Evidenziato**, **apice** e **pedice**, e le **emoji**, disegnate con un
  carattere emoji monocromatico incluso (Noto Emoji).
- **Codice delimitato** in un carattere a spaziatura fissa, colorato secondo la sintassi del suo linguaggio, con
  ogni riga stampata per quanto lungo sia il blocco.
- **Immagini**, compresi i badge dentro una riga di testo, più matematica e diagrammi
  Mermaid alla dimensione del testo circostante invece di essere ingranditi a tutta pagina.
  Un'immagine che non può essere caricata stampa il suo testo alternativo.
- Nel PDF, **collegamenti cliccabili** (web, posta e collegamenti `#heading` all'interno del
  documento), **segnalibri** costruiti dai titoli, e titolo, autore e
  data. Su carta, un collegamento mostra il suo indirizzo.

Comandi: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. I numeri
di riga, l'evidenziazione della sintassi, il piè di pagina, e il formato della pagina PDF,
l'orientamento e i margini si trovano in **Impostazioni → Editor → Esportazione e stampa**. L'anteprima
di stampa, la finestra di salvataggio e ciò a cui si applica ogni impostazione sono descritti in
[Stampa ed esportazione PDF](/docs/print-pdf).

### Documenti lunghi

Il Markdown stampato riempie ogni pagina. Un elenco, una citazione, un blocco di codice, una tabella o un
paragrafo lunghi iniziano nella pagina corrente e continuano nella successiva invece di
saltare a una pagina nuova, e un titolo resta con il testo che lo segue.
Il codice inline lungo va a capo invece di uscire dalla pagina. Una tabella si divide tra
le righe e ripete la sua intestazione.

Il testo resta vettoriale invece di essere tagliato come immagine, quindi è nitido su
carta. Le sequenze lunghe vengono spezzate negli spazi e nessuna parola viene divisa.

Un documento che è per lo più un unico elenco molto lungo si stampa quindi su tutte le pagine
che il suo testo richiede, a grandezza piena. Nulla viene rimpicciolito per entrare, tranne un singolo blocco,
come un'immagine sovradimensionata, che non può essere diviso.

## Impostazioni

**Impostazioni → Markdown** ha quattro schede. Ogni impostazione è anche un comando della palette.

| Impostazione | Predefinito | Comando |
| --- | --- | --- |
| **Modifica** | | |
| Mostra la barra di formattazione sulla selezione | Attivo | `markdown.toggleFormatBar` |
| Cartella per le immagini incollate | assets | `markdown.setAssetsFolder` |
| Nome file per le immagini incollate | pasted-image | `markdown.setImageName` |
| Chiedi il testo alternativo quando si incolla un’immagine | Disattivo | `view.toggleMarkdownImageAltPrompt` |
| Sposta nel cestino al salvataggio le immagini incollate non usate | Attivo | `view.toggleMarkdownTrashUnusedImages` |
| Livelli dell’indice | 1–6 | *Markdown: Imposta il livello superiore dell’indice…* / *Imposta il livello più profondo dell’indice…* |
| Ometti il titolo del documento dall’indice | Disattivo | `view.toggleMarkdownTocSkipTitle` |
| Numera l’indice | Disattivo | `view.toggleMarkdownTocOrdered` |
| Aggiorna l’indice al salvataggio | Disattivo | `view.toggleMarkdownTocOnSave` |
| Tipografia intelligente | Disattivo | `view.toggleMarkdownSmartTypography` |
| Collegamenti wiki | Attivo | `view.toggleMarkdownWikiLinks` |
| Aggiorna i collegamenti quando un file viene rinominato o spostato | Chiedi ogni volta | `markdown.setUpdateLinksOnRename` |
| **Anteprima e PDF** | | |
| Apri i file Markdown in | Editor | `markdown.setDefaultViewMode` |
| Dimensione del carattere dell’anteprima (pixel; 0 è la dimensione incorporata) | 0 | `markdown.setPreviewFontSize` |
| Larghezza del testo dell’anteprima (pixel; 0 è la larghezza incorporata) | 0 | `markdown.setPreviewWidth` |
| Scorri editor e anteprima insieme | Attivo | `view.toggleMarkdownScrollSync` |
| Nascondi il front matter nell’anteprima | Disattivo | `view.toggleMarkdownFrontMatter` |
| Tema dell’anteprima (Segue il tema dell'app / Chiaro / Scuro) | Segue il tema dell'app | `view.toggleMarkdownPreviewTheme` |
| Carica le immagini remote nell’anteprima | Chiedi per ogni documento | `markdown.setRemoteImagePolicy` |
| Esegui il rendering della matematica LaTeX ($…$, $$…$$) | Attivo | `view.toggleMath` |
| **Esportazione HTML** | | |
| Incorpora le immagini locali nell’HTML esportato | Attivo | `view.toggleHtmlExportEmbedImages` |
| Evidenzia il codice nell’HTML esportato | Attivo | `view.toggleHtmlExportHighlightCode` |
| **Linting** | | |
| Esegui il lint dei file Markdown | Attivo | `view.toggleMarkdownLint` |
| Correggi i problemi di lint al salvataggio | Disattivo | `view.toggleMarkdownLintFixOnSave` |
| Ogni regola: attiva o disattiva, e la sua gravità | Vedi [Regole di lint](#lint-rules) | `markdownLint.toggleRule` |

Il nome file delle immagini incollate si indica senza estensione e può usare `{name}`
(il nome del documento), `{date}` e `{time}`; viene aggiunto un numero quando il nome è
già in uso. **Impostazioni → Editor → Visualizzazione** contiene *Mostra il conteggio delle parole nella barra
di stato* (attivo) e *Modalità macchina da scrivere* (disattivata), che valgono anche per il Markdown.
