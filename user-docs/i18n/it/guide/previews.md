---
title: Anteprime intelligenti dei file
description: "Anteprime formattate e in linguaggio semplice di file di dati e di configurazione, dagli alberi JSON, YAML e TOML e dai documenti OpenAPI ai file systemd, ssh e crontab."
source: 67fdd1b02919
---

Molti tipi di file hanno la stessa anteprima a 3 modalità (Editor / Diviso / Anteprima) del
Markdown, che trasforma dati e configurazioni grezzi in qualcosa di leggibile. Ognuna è **attiva per
impostazione predefinita**, e ogni tipo di anteprima ha il proprio interruttore nella scheda **Anteprime dei file**
di **Impostazioni → Editor**.

Qualunque sia il file, gli stessi due comandi cambiano la vista: **`view.togglePreview`**
alterna tra l'editor e l'anteprima completa, e **`view.toggleSplitPreview`**
alterna tra l'editor e una vista divisa editor più anteprima. Agiscono su qualunque tipo di anteprima
abbia il file attivo, quindi non c'è nulla da ricordare per ogni tipo. Un selettore flottante
a 3 modalità compare anche in alto a destra di ogni file con anteprima.

## Dati strutturati e documentazione API

- `.json`, `.yaml` e `.toml` mostrano un **albero dei dati** comprimibile e colorato per tipo.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) mostra i suoi record come un albero
  indicizzato per numero di riga; una riga che non è un singolo valore JSON mostra invece un collegamento
  a essa.
- `.xml` (xsd, xsl, fxml, wsdl, rss e così via) mostra un **albero DOM** fedele
  di tag, attributi e testo. Un `pom.xml` ha invece [una resa
  tutta sua](#maven-poms). Quando un file XML non può essere reso, l'anteprima
  mostra il messaggio del parser con un collegamento **Riga N, colonna M** che
  salta al punto (una vista di sola anteprima passa a Diviso per mostrarlo). Un DTD
  (`.dtd`, `.ent`, `.mod`) non è un documento, quindi non ha anteprima; la sua
  Struttura ne elenca invece le dichiarazioni (vedi
  [Senza il server XML](/docs/xml#without-the-xml-server)).
- Un file JSON o YAML riconosciuto come specifica **OpenAPI 3 / Swagger 2** viene invece
  mostrato come **documentazione API** consultabile: endpoint con badge colorati per il metodo,
  parametri, risposte e schemi. Alterna tra l'albero e la documentazione con
  `structured.toggleView`.

![petstore.yaml in vista Diviso: lo YAML a sinistra e, a destra, la documentazione API intitolata Pet Store 1.0.0 con il suo server e le schede degli endpoint GET e POST che elencano parametri e risposte](/screenshots/docs/openapi-preview.png "Una specifica OpenAPI si presenta in anteprima come documentazione API accanto al suo sorgente.")

## POM di Maven

Un `pom.xml` si presenta in anteprima come un **riepilogo** anziché come l'albero XML generico, che
distribuisce ogni dipendenza su quattro righe annidate. Ottieni coordinate, parent,
URL e SCM, poi moduli, dipendenze, dipendenze gestite, plugin, plugin
gestiti, plugin di reporting, repository, proprietà, e l'insieme proprio di ciascun profilo.
Il nome dell'artefatto e la sua versione sono in colonne allineate, così le versioni
si leggono scorrendo una colonna, e un nome non viene mai spezzato a metà parola in una vista
divisa stretta. Una riga di repository porta l'etichetta *repository di plugin* quando lo è, e
*non Maven Central* quando il suo URL punta altrove. La riga di un profilo dice quando
Maven lo attiva (*si attiva quando: jdk [17,), property env.CI*) accanto al suo
segno *attivo per impostazione predefinita*.

Il riepilogo risolve i rimandi che altrimenti ti costringerebbero a risalire il file:

- Una **versione `${property}` viene risolta**, con il riferimento mantenuto accanto
  (`5.10.2  ${junit.version}`), comprese le proprietà definite in base ad altre
  proprietà e le proprietà predefinite `project.*`.
- Una **versione vuota viene completata** dal `<dependencyManagement>`
  o dal `<pluginManagement>` del file stesso ed etichettata *gestita* (`2.0.17  managed`).
- Per un file locale viene letta anche la **catena dei parent accanto**, tramite
  `<relativePath>` (il `../pom.xml` predefinito di Maven) o, quando non lo trova, il
  pom del parent nel tuo repository locale, e così pure i **BOM** che il file
  importa, cercati nel repository locale. Una versione che gestiscono mostra il suo
  numero con la sua origine: *da reactor-parent 2.0.0*, *da junit-bom 5.11.0
  (import)*. La riga del parent nomina i file che ha letto.

Dove i file non sanno rispondere, il riepilogo lo dice: una versione vuota sotto un
`<parent>` dichiarato che non è stato trovato riporta *ereditata*, un `${…}` sospeso
riporta *non risolto*, e una versione che un BOM probabilmente gestisce ma che il riepilogo
non riesce a fissare riporta *probabilmente da* quel BOM. Un file remoto (SFTP) mantiene la
lettura a file singolo. Il riepilogo non è comunque un effective pom: i profili, i BOM
importati da un parent e le riscritture di `<relativePath>` tramite le impostazioni non vengono
seguiti.

Il riepilogo è un punto da cui lavorare, non solo da leggere. Una riga ti porta al suo
elemento nell'editor, il titolo di una sezione ne comprime le righe (**Proprietà**
parte compressa in un pom con più di dodici proprietà), e un campo **Filtra le righe…**
in alto restringe ogni sezione alle righe che contengono il testo. Un pom che
non si analizza indica la riga e la colonna dell'errore, e il messaggio è un
collegamento a esso.

Qualsiasi file chiamato `pom.xml` o `*.pom` è idoneo, più tutto ciò che all'analisi risulta un
pom, così anche un `pom-template.xml` o un `effective-pom.xml` hanno la stessa vista.
**`pom.toggleView`**, o **Mostra come albero XML** nel menu del clic destro dell'anteprima,
passa alla resa XML standard e viceversa. Impostazioni → Editor → Anteprime
dei file disattiva del tutto il riepilogo.

I pom hanno anche un [sottomenu Maven](/docs/maven#the-maven-submenu) nel loro
menu del clic destro.

![Un pom.xml in modalità Anteprima: il nome dell'artefatto shelf-debug-demo e le sue coordinate, poi Dipendenze con junit-jupiter 5.13.4 nello scope test, Plugin con le loro versioni in colonna e Proprietà con i loro valori, sotto un filtro delle righe](/screenshots/docs/pom-preview.png "L'anteprima di riepilogo di un pom.xml: le versioni si leggono lungo una colonna.")

## File di configurazione, decodificati in linguaggio semplice

![deploy.crontab in vista Diviso: ogni pianificazione decodificata a destra, come Ogni 15 minuti e Alle 02:30, dal lunedì al venerdì, con i prossimi orari di esecuzione, e una riga errata segnalata con il minuto 99 fuori intervallo](/screenshots/docs/crontab-preview.png "Un crontab decodificato: ogni pianificazione in linguaggio semplice con le sue prossime esecuzioni, e una riga malformata segnalata.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): ogni pianificazione in linguaggio semplice
  (`30 2 * * 1-5` diventa "At 02:30, Monday through Friday"), i prossimi orari di attivazione,
  e le macro `@reboot` / `@daily`. Le righe malformate sono segnalate con l'errore
  del campo.
- **fstab**: ogni riga di mount decodificata, la specifica del dispositivo (UUID / LABEL / percorso / CIFS
  / NFS), il punto di mount, il filesystem e le opzioni.
- Unità **systemd** (`.service` / `.timer` / `.socket` / …): ogni direttiva
  spiegata, con l'`OnCalendar=` di un `.timer` decodificato in linguaggio semplice più i suoi prossimi
  inneschi.
- **Configurazione SSH**: un riepilogo della connessione in una riga per ogni blocco `Host` più la spiegazione
  delle opzioni.
- **Dockerfile**: un riassunto per ogni fase di build (immagine di base, porte, directory di lavoro, utente,
  entrypoint, health check).
- Workflow di **GitHub Actions** (rilevati dal contenuto): un riassunto in linguaggio semplice
  dei trigger (con i cron di `schedule:` decodificati) e del runner e dei passi di ogni job.

## Timeline Markwhen

Un file [Markwhen](https://markwhen.com) (`.mw` o `.markwhen`) si presenta in anteprima come una
**timeline**. Ogni riga è un evento: una data o un intervallo, i due punti, poi il
testo, come in `2026-02 / 2026-04: Design and prototype #Work`. Un titolo `#`
apre un gruppo, una riga `#Tag: color` nell'intestazione colora gli eventi con quel
tag, e `title:` dà un nome alla timeline. Una riga che l'anteprima non sa leggere viene saltata, così
un file scritto a metà mostra comunque il resto.

- **Alterna vista timeline / calendario** (`markwhen.toggleView`, anche nel
  menu del clic destro dell'anteprima) passa a un **calendario** mensile. Editora
  ricorda la vista per ogni file. Gli eventi che coprono più di dieci anni sono
  troppo ampi per il calendario, che allora dice di usare la timeline.
- **Esporta timeline in JSON…** (`markwhen.exportJson`, anche nel menu del clic
  destro) salva la timeline analizzata: il suo titolo, i colori dei tag, i gruppi, e per ogni
  evento l'etichetta, i tag, la riga e le date.
- Il [modello di file](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  avvia un anno con gruppi, intervalli e tag colorati.

## Notebook Jupyter

Un notebook Jupyter (`.ipynb`) si apre come testo JSON. La sua anteprima mostra il
notebook come lo mostra Jupyter, al posto dell'albero JSON:

- Le **celle Markdown** sono rese come Markdown, con le immagini allegate alla
  cella.
- Le **celle di codice** sono evidenziate nel linguaggio del notebook sotto il loro
  `In [n]:`. `In [ ]:` indica una cella mai eseguita.
- Gli **output** vengono dopo la loro cella:
  - il testo stampato, e ciò che è andato su `stderr`;
  - ogni valore nella sua forma testuale, che è il modo in cui si presenta una tabella pandas; il
    valore della cella stessa (la sua ultima espressione) compare sotto `Out [n]:`, come in
    Jupyter;
  - le immagini (PNG, JPEG, GIF e SVG);
  - il traceback di un errore, senza i codici colore.

Nulla in un notebook viene eseguito. Un output che è solo HTML mostra il suo testo, e
un widget interattivo viene nominato anziché disegnato. L'anteprima è in sola lettura:
modifica il JSON nell'editor, o il notebook in Jupyter, e l'anteprima
si aggiorna. Le sue righe non sono quelle del JSON, quindi non scorre insieme
all'editor, e un doppio clic non salta al sorgente. Si stampa e si esporta
in PDF come un file Markdown.

Un notebook in nbformat 3 o precedente, o uno che non è JSON valido, mostra perché
non può essere letto. Disattiva l'anteprima con **Anteprima dei notebook Jupyter** nella
scheda **Anteprime dei file**; il notebook mostra allora l'albero JSON.

## Visualizzatori

- I file `.pdf` si aprono in un **visualizzatore di pagine** in sola lettura (rasterizzato tramite PDFBox). La sua
  barra superiore cambia pagina e fa zoom: −, +, **Adatta** e **1:1**. La rotellina del
  mouse fa zoom attorno al puntatore, Ctrl/Cmd+rotellina fa zoom più velocemente, e anche il pinch
  sul touchpad fa zoom; Shift+rotellina sposta in orizzontale, Alt+rotellina sposta in basso, uno scorrimento
  laterale sposta la vista, e anche il trascinamento, come nella [Mappa del progetto](/docs/project-map#panning-and-zooming).
- Le immagini (`.png`, `.jpg`, `.gif` e `.bmp`) si aprono in un
  **visualizzatore di immagini** in sola lettura con gli stessi pulsanti −, +, **Adatta** e **1:1**; Ctrl+rotellina fa zoom.
- I file `.svg` restano XML modificabile ma guadagnano un'anteprima **vettoriale** in tempo reale: viene disegnata
  tramite il canvas JavaFX di JSVG e ridisegnata alla dimensione in cui viene mostrata, così
  resta nitida a qualsiasi zoom invece di sfocarsi oltre il 200% come fa una bitmap
  ridimensionata. I file trasparenti hanno dietro una scacchiera, così un'icona bianca
  su sfondo trasparente è visibile invece di sembrare un riquadro vuoto.
  Un SVG che non può essere disegnato mostra il messaggio del parser e un collegamento **Riga N, colonna
  M** all'errore, come l'anteprima XML.
  I badge Markdown e ogni percorso di esportazione (PDF, stampa, Word, ODF) restano rasterizzati.
- I file binari si aprono come [dump esadecimale](/docs/editing#hex-viewer) in sola lettura.

Con un PDF o un'immagine nella scheda attiva, **Vista: Ingrandisci testo**, **Vista: Riduci
testo** e **Vista: Reimposta zoom testo** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) e i loro tasti ne fanno lo zoom, come i suoi pulsanti −, + e 1:1.

Ogni anteprima può **esportare in PDF** dal suo menu del clic destro, e *File:
Stampa anteprima…* (`preview.print`) e *File: Esporta anteprima in
PDF…* (`preview.exportPdf`) agiscono su qualunque tipo di anteprima abbia il file attivo. Le anteprime ad albero
e di riepilogo vanno a pagina nuova tra una riga e l'altra, un file OpenAPI produce la sua
vista di documentazione quando è quella mostrata, e un file che non si analizza
non ha nulla da esportare finché l'errore di sintassi non viene corretto. Un albero molto lungo si ferma a
4.000 righe e lo dice. Le schede delle immagini si stampano e si esportano con *File: Stampa…* e
*File: Esporta in PDF…*. Vedi [Stampa ed esportazione PDF](/docs/print-pdf).
