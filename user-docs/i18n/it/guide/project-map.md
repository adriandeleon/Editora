---
title: Mappa del progetto
description: "Esplora un progetto come colonne su un'area di disegno, visualizza i file in anteprima nelle schede, cerca nella mappa e orientati con la panoramica."
source: 6da82e76ffcf
---

La Mappa del progetto mostra il progetto su un'area di disegno spaziale, in una **finestra
propria**: una colonna per cartella, la struttura di un file subito dopo, e schede di codice
in sola lettura che rispondono alle domande sul codice dell'editor accanto alla mappa. La
[finestra strumenti Progetto](/docs/workspace#projects) continua a mostrare l'albero.

## Avvio rapido

1. Premi `Alt+Shift+1` (`⇧⌘1` su macOS, `C-c o m` in Emacs) per aprire la finestra della mappa.
2. Fai clic su una cartella per aprirne la colonna; fai clic su un file per aprirlo nell'editor.
3. Fai clic sull'**occhio** di un file, o premi `Shift+Enter`, per una scheda di anteprima in sola lettura.
4. Scrivi in **Cerca nella mappa…** (`Ctrl+F`, `C-s` in Emacs) per trovare qualsiasi file, `@declaration` o `%text`.
5. `Alt+Left` / `Alt+Right` vanno indietro e avanti; **?** elenca ogni gesto e tasto.

## Tastiera

L'area di disegno è interamente navigabile da tastiera.

| Tasto | Risultato |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` su macOS, `C-c o m` in Emacs) | Apre o chiude la finestra della mappa, da qualsiasi punto |
| `Alt+F1` (`C-c o r` in Emacs) | Mostra il file attivo sulla mappa, da qualsiasi punto |
| Tasti freccia | Si muovono lungo il flusso (dentro una cartella, la struttura di un file o una dichiarazione; indietro al genitore) e tra gli elementi fratelli |
| `Ctrl+N` / `Ctrl+P` | Seleziona l'elemento fratello successivo o precedente |
| `Page Down` / `Page Up` | Si sposta di dieci righe, fermandosi alla fine della colonna |
| `Home` / `End` | Seleziona la prima o l'ultima riga della colonna (`Shift+Home`: la prima riga della prima colonna) |
| Digitare un nome | Salta alla riga successiva della colonna il cui nome inizia con ciò che hai digitato |
| `Enter` o `Space` | Apre il file selezionato o la scheda di una dichiarazione, oppure espande o comprime la cartella selezionata |
| `Shift+Enter` | Apre o chiude la scheda di anteprima del file o della dichiarazione selezionati |
| `Backspace` | Seleziona il genitore (la cartella del progetto dalla prima colonna) |
| `Alt+Left` / `Alt+Right` | Va indietro o avanti tra i punti che hai visitato |
| `Ctrl+F` (`⌘F` su macOS, `C-s` in Emacs) | Porta il focus sul campo di ricerca della mappa |
| `F3` / `Shift+F3` | Passa al risultato della ricerca successivo / precedente |
| `/` | Porta il focus sul filtro della colonna corrente; `Enter` lì torna alla mappa sul primo risultato |
| `Ctrl+0` (`⌘0` su macOS) | Adatta l'intera mappa alla finestra |
| `F2` | Rinomina il file o la cartella selezionati |
| `Delete` | Elimina la selezione, come nell'albero |
| Tasto menu o `Shift+F10` | Apre il menu contestuale della riga selezionata, con Anteprima, Struttura, Note personali, Dipendenze, Chiudi colonna e Chiudi gli altri rami |
| `Alt`+frecce / `Alt`+`Shift`+frecce | In una scheda con il focus: la sposta / la ridimensiona |
| `Ctrl+F` (`⌘F` su macOS, `C-s` in Emacs) | In una scheda con il focus: cerca nella scheda; `Enter` / `Shift+Enter` o `F3` / `Shift+F3` scorrono i risultati |
| `Alt+Page Up` / `Alt+Page Down` | In una scheda di dichiarazione: mostra la dichiarazione precedente / successiva del file. In una scheda di file: sposta il cursore alla dichiarazione prima / dopo |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` su macOS) | Mentre un percorso è in riproduzione: la tappa successiva / precedente |
| Tasto menu o `Shift+F10` | In una scheda con il focus: apre il suo menu al cursore (vedi [Leggere il codice in una scheda](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (mappature Emacs e IntelliJ; `⌘7` in IntelliJ su macOS) | In una scheda con il focus: apre la sua colonna Struttura e ci entra, o torna alla scheda |
| `F12` / `Shift+F12` (mappature CUA e VS Code) | In una scheda con il focus, o su una riga di dichiarazione: Vai alla definizione / Trova utilizzi, con le risposte come schede sulla mappa |
| `Ctrl+Shift`+frecce | Sposta la tastiera sulla scheda più vicina in quella direzione, da una scheda o dalla riga selezionata |
| Tasto di File recenti (`Ctrl+E` in IntelliJ, `Ctrl+R` in VS Code) | Passa a un'altra scheda aperta per nome |
| `F7` / `Shift+F7` | La modifica successiva / precedente nella scheda Modifiche |
| `Escape` | In una scheda: chiude la sua barra di ricerca, poi la scheda. Sulla mappa: termina un percorso in riproduzione, chiude le schede aperte (non quelle fissate), poi azzera la ricerca (la tua posizione resta; `Alt+Left` torna a prima), poi torna alla finestra dell'editor |

Questi tasti raggiungono la mappa in ogni mappatura mentre ha il focus, comprese le
combinazioni che una mappatura associa ad altro, come `Ctrl+N` o `Ctrl+0`. `Tab`
si sposta solo tra i controlli che puoi vedere.

**Ogni riga e ogni pulsante della mappa è un comando.** Le opzioni e le voci
del menu ⋯, i filtri e **Azzera**, la barra dello zoom, le frecce e l'elenco dei risultati della ricerca,
Mostra nascosti, il blocco e la chiusura di una colonna, le righe dei menu di una riga, di una
dichiarazione e di una scheda, i pulsanti, la barra di ricerca e il margine di una scheda, e le
barre e i menu delle schede Modifiche, Cronologia, Dipendenze, Metriche del codice e Grafo dei
simboli hanno ciascuno un comando *Mappa del progetto:* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Eseguili dalla palette dei comandi, o assegna loro dei tasti in Impostazioni →
  Mappature tasti; una riga di menu mostra il suo tasto.
- Ciascuno agisce su ciò su cui si trova la tastiera della mappa: la riga selezionata, la scheda, il
  punto in una scheda.
- Le viste di lavoro, i percorsi, i punti della barra di navigazione e le schede aperte si scelgono
  da un elenco (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Dove la riga o il pulsante non farebbe nulla, la riga di stato della mappa dice perché.

## La finestra della mappa

Fai clic su **Mappa** accanto al campo di ricerca della finestra strumenti Progetto, premi
`Alt+Shift+1` (`⇧⌘1` su macOS, `C-c o m` in Emacs), o esegui *Progetto:
Apri / chiudi la finestra della mappa del progetto* (`project.toggleMapView`) per aprirla; se è
già aperta viene in primo piano. Il tasto e il comando funzionano anche con la
finestra strumenti Progetto chiusa, e chiudono la finestra della mappa quando è quella la finestra
in uso.

![La finestra della Mappa del progetto: colonne per le cartelle debug, java e src, una colonna intitolata main / java / com / example / shelf per una catena di cartelle con un solo figlio con Shelf.java selezionato, la colonna Struttura del file, e una colonna che elenca record, campo, costruttore e metodi della classe Shelf](/screenshots/docs/project-map.png "La Mappa del progetto segue il file aperto: una colonna per cartella, le cartelle con un solo figlio riunite in una colonna, e la struttura di un file subito dopo.")

- **Una finestra propria.** La finestra della mappa è ridimensionabile e può stare accanto alla finestra
  dell'editor o su un altro schermo. Non resta sopra la finestra dell'editor:
  aprire un file dalla mappa porta in primo piano la finestra dell'editor. Si chiude con
  la sua finestra dell'editor o con il progetto.
- **Ricordata.** Se la finestra era aperta, dove, e se era
  massimizzata viene ricordato per area di lavoro, così un'area di lavoro che aveva per ultima la mappa
  aperta la riapre, anche con la finestra strumenti Progetto chiusa.
- **Senza un progetto**, la mappa resta sulla cartella su cui l'hai aperta mentre
  apri file e cambi scheda; chiudila e riaprila per mappare la cartella della
  scheda corrente.
- **Una riga di stato propria.** Tutto ciò che la mappa ha da dirti compare nella
  riga di stato sotto la mappa, non nella finestra dell'editor: una cartella che non riesce a leggere,
  il limite di righe, cosa ha trovato la ricerca, e l'esito di uno spostamento, di un annullamento o di
  un'eliminazione.
- **Guida.** Il pulsante **?** elenca ogni gesto del mouse e ogni tasto, comprese schede,
  note, la ricerca e come capire dove ti trovi, nella tua lingua.
- **I lettori di schermo** leggono le righe sullo schermo come un albero, e la riga selezionata ha
  il focus del lettore. Ne annunciano gli stati, la cartella in cui si trova, la posizione
  tra le righe visibili e, durante una ricerca, quale risultato è ("risultato 2 di
  14").

## Colonne

La mappa mostra il progetto come colonne in stile Miller: selezionare una cartella mostra
i suoi figli nella colonna successiva, e più rami aperti stanno fianco a fianco
senza mescolarsi.

La prima colonna elenca i file e le cartelle propri del progetto sotto il nome del
progetto. Fai clic su quel titolo (o sul primo elemento della barra di navigazione) per selezionare la cartella del progetto,
e fai clic destro per il menu della cartella.

Una catena di cartelle con un solo figlio, come `src/main/java/com/acme` in un progetto
Java, si apre con un clic e appare come **una sola colonna** intitolata
`src / main / java / com / acme`; ogni cartella della catena resta nella
barra di navigazione.

- **Fai clic su un file** per aprirlo in una scheda dell'editor. Se preferisci selezionare i file
  con un clic e aprirli con un doppio clic o con `Enter`, disattiva **Un clic
  apre i file** nel menu ⋯.
- **Fai clic su una cartella** per selezionarla e mostrarne la colonna; fare clic su una cartella che è
  già aperta la seleziona e porta in vista la sua colonna. La **freccia** di una cartella
  la espande o la comprime, e la **×** di una colonna chiude quel ramo
  (un'intera catena di cartelle in una volta).
- ⋯ → **Comprimi tutto** riduce la mappa al percorso in cui ti trovi: chiude
  ogni colonna tranne la prima e quelle che portano alla selezione, con le
  schede aperte da esse. **Chiudi gli altri rami** di una riga mantiene solo la strada fino a
  quella riga.
- ⋯ → **Direzione** imposta il verso: da sinistra a destra (predefinito), da destra a sinistra,
  dall'alto in basso o dal basso in alto. La direzione dei connettori e la navigazione con i tasti freccia
  cambiano insieme, e la direzione viene ricordata per area di lavoro.
- Trascina l'intestazione di una colonna per riposizionarla e usa il suo lucchetto per evitare spostamenti
  accidentali. Il lucchetto compare solo mentre usi quella colonna (il puntatore è sopra
  di essa o la tastiera è al suo interno) o una volta bloccata.
- Le colonne si dimensionano sul nome caricato più lungo, fino a un limite. Un nome più lungo
  viene accorciato dove differisce dai vicini, mantenendo la sua
  estensione, così i nomi simili restano distinti; il suggerimento mostra il nome completo.
- I file e le cartelle ignorati, di dipendenze (`node_modules`), vendorizzati e generati
  sono **disegnati attenuati**, e il loro suggerimento dice perché. ⋯ → **Nascondi ignorati e
  generati** li toglie dalla mappa.
- Fai clic sull'**icona Struttura** di un file, subito prima dell'occhio, per aprire una colonna con
  le sue classi, i suoi metodi o i suoi titoli. Vedi [Struttura dei file](/docs/project-map-code#file-structure).

I file nascosti (che iniziano con un punto) seguono **Impostazioni → Area di lavoro → Mostra i file nascosti nell'albero
del progetto**, attiva per impostazione predefinita: `.github/`, `.editorconfig`,
`.gitignore` e `.env` sono file del progetto. Il `.git` del repository stesso non viene mai
elencato, con l'impostazione attiva o disattivata. La casella **Mostra nascosti** di una colonna
sostituisce l'impostazione solo per quella cartella.

### Spostamento e zoom

- Trascina in qualsiasi punto per spostare la vista, anche partendo da una riga, e usa la rotella del mouse per lo zoom
  attorno al puntatore; `Shift` o `Alt` con la rotella spostano invece la vista.
- **Adatta alla finestra**, **Centra la riga selezionata** e **Ripristina la vista** ricentrano la disposizione. Lo zoom va
  dal 15% al 225%, così Adatta alla finestra può mostrare anche una mappa grande.
- Sotto il 60% le colonne diventano **blocchi con etichetta**: ogni riga è una barra, i risultati
  sono nel colore d'accento, e ogni colonna porta come etichetta il suo titolo, quanti
  elementi elenca e quanti corrispondono.
- La panoramica nell'angolo si può cliccare o trascinare; resta sulla mappa ed è
  nascosta nelle finestre piccole. Quando la barra dello zoom o la panoramica coprono una riga
  sotto il puntatore, sbiadiscono e lasciano passare il puntatore fino a quella riga.

### Filtri

Filtra globalmente per stato aperto, non salvato, modificato in Git, con segnalibro, con note personali,
**Problemi** o **TODO** e per tipo di file. I risultati e le cartelle che li contengono
restano in evidenza mentre tutto il resto sbiadisce (ancora leggibile), o sparisce con
**Nascondi il resto**. Il filtro Git include i file dentro una cartella nuova, non tracciata.
**Azzera** disattiva i filtri e azzera la ricerca. Ogni colonna diversa dalla radice
ha anche un filtro fuzzy per nome e una casella **Mostra nascosti**.

**Nascondi il resto**, una casella nella riga dei filtri, toglie dalla mappa le righe che un filtro
non trova invece di attenuarle, così restano solo i risultati e le
cartelle che portano a essi. Senza un filtro attivo non fa nulla.

- Le righe nascoste vengono sempre contate: un badge ambra **N righe nascoste** compare
  accanto alla casella, e il conteggio nell'intestazione di ogni colonna indica *mostrate/totali* (per
  esempio `1/5`).
- Una riga in corsivo *N nascoste* sta sotto le righe della colonna, o sulla sua riga vuota
  quando nella colonna non resta nulla.
- Le righe **+N altri…** e **Cartella vuota** restano, e le colonne aperte di una cartella nascosta
  spariscono con essa.
- Deseleziona la casella per riportare le righe attenuate. La scelta viene ricordata per
  area di lavoro.

### Il menu delle opzioni

Il **menu delle opzioni (⋯)** contiene, in tre gruppi:

- le opzioni **Mantieni lo zoom attuale**, **Centra la nuova colonna**, **Un clic apre i
  file**, **Compatta catene di cartelle**, **Righe compatte**, **Nascondi ignorati e
  generati**, **Mostra modifiche recenti**, **Mostra dipendenze della selezione**,
  **Segui il debugger**, **Mostra i chiamanti come schede**, **Sposta le schede di lato**, **Nascondi tutte le note
  personali aperte**, **Seleziona sempre il file aperto**, **Direzione ▸** e **Massimo di schede aperte ▸**;
- **Mostra il file attivo**, **Panoramica del progetto**, **Dipendenze del progetto**,
  **Metriche del codice del progetto**, **Rivedi modifiche**, **Schede aperte**, **Riordina schede**,
  **Raccogli schede**, **Comprimi tutto**, **Viste di lavoro ▸** e **Percorsi ▸**;
- **Stampa…**, **PDF…** ed **Esporta ▸**.

Mantieni lo zoom attuale, Centra la nuova colonna, Un clic apre i file, Compatta catene di
cartelle, Segui il debugger, Mostra i chiamanti come schede e Sposta le schede di lato sono attive per impostazione predefinita; ogni opzione attiva/disattiva tranne
Nascondi tutte le note personali aperte viene ricordata per area di lavoro.

Con Mantieni lo zoom attuale e Centra la nuova colonna, aprire una cartella conserva la
scala attuale e porta in vista la sua nuova colonna, e una nuova scheda viene centrata nella
finestra. Disattivare la conservazione dello zoom ripristina l'adattamento al contenuto quando la mappa
si espande.

**Righe compatte** fa stare più righe sullo schermo; ogni colonna mostra allora il suo filtro,
Mostra nascosti e il lucchetto solo mentre il puntatore è sopra di essa, contiene la selezione,
o uno di essi è impostato.

### Menu delle righe

Fai clic destro su un nodo per **Anteprima**, **Mostra struttura**, **Note personali**,
**Chiudi colonna** e **Chiudi gli altri rami**, poi le stesse azioni Nuovo, Maven, rinomina,
elimina, mostra, terminale, Cronologia locale e Git disponibili nell'albero.

- Il menu di un file aggiunge **Test / soggetto correlato**, e quello di una cartella aggiunge **Trova nella
  cartella…** e Git ▸ **Mostra cronologia Git** (vedi
  [Seguire il codice](/docs/project-map-code#following-the-code)).
- Un file o una cartella ha anche **Copia permalink**; una cartella o un file sorgente
  **Dipendenze**, una cartella **Metriche del codice**, e un file o una cartella modificati
  **Mostra modifiche** (vedi [Dipendenze e metriche del codice](/docs/project-map-review#dependencies-and-code-metrics)
  e [Rivedere le modifiche](/docs/project-map-review#reviewing-changes)).
- Rinomina, Nuova cartella, Elimina, Annulla spostamento e Mostra restano nella finestra della mappa e
  chiedono lì; una cartella o un file creati dalla mappa vengono mostrati e selezionati su di essa.
  Le altre azioni portano in primo piano la finestra dell'editor.

## Schede di anteprima

Fai clic sull'**occhio** di un file (o selezionalo e premi `Shift+Enter`) per una scheda di anteprima
in sola lettura, mobile, ridimensionabile e con evidenziazione della sintassi, nel carattere dell'editor;
fai di nuovo clic sull'occhio, o premi di nuovo `Shift+Enter`, per chiuderla.

- L'anteprima usa il testo non salvato del buffer quando disponibile, lo dice, e segue
  le modifiche successive. **Apri** la trasforma in una normale scheda dell'editor.
- Una scheda di codice si apre dopo l'intestazione di licenza del file.
- Il badge delle note personali di un file apre la sua scheda di anteprima con le note attaccate
  accanto (vedi [Note sulle schede](/docs/project-map-review#notes-on-cards)). Il badge di una
  cartella apre una scheda di nota modificabile per la cartella.

![Una scheda di anteprima in sola lettura di Shelf.java sulla Mappa del progetto, aperta dopo la colonna del file e collegata alla sua riga da un connettore, che mostra Java con evidenziazione della sintassi, con l'ultima modifica del file e i pulsanti della scheda nell'intestazione](/screenshots/docs/project-map-card.png "Una scheda di anteprima si apre nel verso della mappa, dopo la colonna del file.")

Le schede servono per un'occhiata accanto alla mappa; **Apri** porta il file nell'editor
per leggerlo e modificarlo. Il lucchetto di una scheda lo dice: *Anteprima di sola lettura; aprila per
modificarla*.

### Dove si apre una scheda

Una scheda, di codice o di nota, si apre come una nuova colonna: dopo la colonna della sua riga
nel verso della mappa (a destra quando la mappa va da sinistra a destra, sotto
quando va verso il basso, e così via), all'altezza della sua riga, e dopo qualsiasi colonna o scheda
già aperta lì.

- Una seconda scheda aperta da una riga della stessa colonna si allinea alla prima:
  allo stesso bordo sinistro e sotto di essa quando la mappa va in orizzontale, allo stesso
  bordo superiore e accanto quando va verso l'alto o verso il basso.
- La mappa si sposta poi per mettere la scheda al centro della finestra, con la sua riga
  ancora in vista. Questo segue **Centra la nuova colonna** nel menu delle opzioni (⋯), come
  fanno le colonne.
- Con Centra la nuova colonna disattivata, la mappa non si sposta mai per una scheda: una scheda si apre dopo
  la sua colonna quando c'è spazio nella finestra, altrimenti accanto alla
  colonna, all'altezza della sua riga, senza coprire le cartelle che portano al
  file, il punto in cui si aprirà la sua colonna successiva, la barra dello zoom o la
  panoramica.
- Una scheda di dichiarazione aperta dalla colonna Struttura di una scheda si apre alla sua destra,
  all'altezza della sua riga, e una aperta dalla colonna Struttura della mappa si apre dopo
  quella colonna.
- **Sposta in uno spazio libero** nel menu di una scheda la ricolloca.
- **Le schede si tengono a distanza l'una dall'altra.** Quando una scheda di codice si apre, o la
  trascini, la ridimensioni o la sposti con i tasti, le schede che copre si spostano di lato
  trasversalmente al flusso della mappa (in basso o in alto quando va in orizzontale, a destra o a sinistra quando
  va verso il basso o verso l'alto), e a loro volta spingono le schede che a quel punto coprono. La scheda che hai
  spostato resta dove l'hai messa. Una scheda che verrebbe spinta sopra il bordo superiore della mappa
  (o oltre il suo bordo sinistro) va invece dall'altra parte, così la sua barra del titolo resta
  raggiungibile. Disattiva questo comportamento con ⋯ → **Sposta le schede di lato**;
  le schede riportate da una vista di lavoro o dall'ultima sessione non spingono mai.
- ⋯ → **Riordina schede** sposta le schede che si coprono a vicenda finché nessuna lo fa.
  Ciascuna si sposta trasversalmente al flusso della mappa (in basso quando va in orizzontale, a destra quando
  va verso il basso o verso l'alto), oltre la scheda che copriva, con la sua colonna Struttura e le
  note; le schede che non coprono nulla restano dove sono.
- ⋯ → **Raccogli schede** dispone ogni scheda aperta in righe nella finestra, la più
  usata di recente per prima, lontano dalla barra dello zoom e dalla panoramica: un modo rapido per ritrovare
  le schede lasciate indietro spostando la vista. Le righe che non ci stanno continuano sotto.

### Spostarsi tra le schede

Le schede di anteprima e di nota stanno sulla mappa come colonne: spostare la vista le porta con sé,
lo zoom le scala insieme alle colonne intorno, e puoi trascinare una scheda oltre
il bordo della finestra e tornarci più tardi spostando la vista.

- La panoramica segna ogni scheda aperta, e ⋯ → **Schede aperte** le elenca, la
  più usata di recente per prima; fai clic su un segno o scegline una per riportare quella scheda
  in vista con la tastiera al suo interno.
- **Cambia scheda…**, la prima voce di quel menu, o il tasto di File recenti digitato sulla mappa
  (`Ctrl+E` nella mappatura IntelliJ, `Ctrl+R` in quella di VS Code), elenca le schede aperte
  per nome, partendo da quella in cui eri prima: scrivi per filtrare, `Enter` per
  andarci.
- `Ctrl+Shift`+tasti freccia spostano la tastiera sulla scheda più vicina in quella
  direzione, da una scheda o dalla riga selezionata della mappa; la mappa si sposta solo
  quando quella scheda è in parte fuori dalla vista.
- Con una scheda che ha il focus, `Alt`+tasti freccia la spostano e `Alt`+`Shift`+tasti freccia
  la ridimensionano. L'angolo di ridimensionamento di una scheda resta sotto il puntatore a qualsiasi zoom.
- Le schede, la barra dello zoom e la panoramica non si nascondono mai a vicenda. Ogni scheda
  mantiene anche un connettore attivo verso la sua riga di origine.

### Cosa mostra una scheda

- Le anteprime delle immagini supportano i formati bitmap comuni.
- La scheda di un file binario ne mostra dimensione, tipo e data con **Mostra nel file
  manager** invece dei suoi byte.
- Un file molto lungo viene colorato per le sue prime righe, e la scheda dice quante
  sono. Una scheda tagliata al suo limite di visualizzazione dice quanto mostra (*Righe
  1–7.515 mostrate di 9.135*) e termina con una riga, *L’anteprima finisce qui; Apri per leggere il
  resto*, che apre il file quando ci fai clic.
- I pulsanti **−** e **+** di una scheda di testo o di immagine ridimensionano il suo contenuto oltre allo
  zoom della mappa, così una scheda può restare leggibile quando la mappa è rimpicciolita.

Per impostazione predefinita sono aperte al massimo **otto schede** alla volta, anteprime e note
insieme; aprirne un'altra sostituisce quella usata meno di recente che non è
fissata. ⋯ → **Massimo di schede aperte ▸** sceglie un altro limite (6, 8, 12, 16 o 24),
ricordato per area di lavoro; **Mappa del progetto: Più schede aperte** e **Meno schede
aperte** li scorrono. Abbassarlo chiude le schede non fissate usate meno di recente
oltre il nuovo limite. Una domanda con risposta in forma di schede (Trova utilizzi, chiamanti…)
ne apre due in meno del limite, sei per impostazione predefinita. Ogni scheda di codice aperta è un
editor attivo a sé, circa 2,3 MB di memoria, quindi un limite più alto costa memoria, non
velocità. Le schede Panoramica, Modifiche, Cronologia, Dipendenze, Metriche del codice, Grafo dei simboli
e Documentazione esistono una per tipo e non contano per il limite.

- **Fissa** una scheda dalla sua barra del titolo, o con **Scheda** ▸ **Fissa la scheda** nel suo menu, per tenerla
  aperta finché non la chiudi con la sua **×**: non viene mai chiusa per fare
  spazio, e chiudere la sua cartella, **Comprimi tutto**, **Chiudi gli altri rami**,
  `Escape` sulla mappa o un percorso che va avanti la lasciano tutti aperta. Quando ogni scheda
  è fissata, una nuova scheda viene rifiutata, e la riga di stato ti chiede di sbloccarne una.
- **Cerca in una scheda** con `Ctrl+F` (`⌘F` su macOS, `C-s` in Emacs) mentre la
  scheda ha la tastiera, o con **Cerca nella scheda…** nel suo menu. Una barra di ricerca si apre
  sotto la barra del titolo con *k di N*, precedente e successivo, e **Aa** per
  maiuscole/minuscole. Ogni risultato è evidenziato, quello attuale in modo più marcato. `Enter` e
  `Shift+Enter` (o `F3` e `Shift+F3`) scorrono i risultati. `Escape`
  chiude la barra di ricerca lasciando il risultato selezionato; un secondo `Escape` chiude
  la scheda.
- **Chi l'ha modificato per ultimo.** In un progetto Git la riga di stato di una scheda termina con
  l'ultima modifica al suo file, o alle righe di una scheda di dichiarazione: *Ultima modifica: Ada,
  3 giorni fa*. Passaci sopra per l'oggetto del commit. **Annota**, nel sottomenu
  **Git** ▸ del menu della scheda accanto a **Mostra cronologia Git del file**, apre il file con le
  [annotazioni di blame](/docs/git#blame).

## Cercare nella mappa

La finestra della mappa ha un proprio campo di ricerca, **Cerca nella mappa…**, in alto (il
campo della finestra strumenti Progetto filtra solo l'albero). `Ctrl+F` (`⌘F` su macOS,
`C-s` in Emacs) nella finestra della mappa ci salta. La ricerca copre **l'intero
progetto**, fino a 200.000 file e 64 livelli di profondità, e risponde mentre scrivi.

- Scrivi un **nome** per trovare file e cartelle. Una cartella trovata viene selezionata e
  aperta.
- Scrivi parte di un **percorso**, come `core/v1/types.go` o `cmd/kube-scheduler`,
  per restringere un nome di file comune; più parole devono corrispondere tutte al percorso. Termina la
  query con `/` per trovare solo cartelle.
- Inizia con **`#`** per trovare solo file, o con **`@`** per trovare dichiarazioni
  (`@NewScheduler`), come in [Cerca ovunque](/docs/navigation#search-everywhere).
  Una dichiarazione viene mostrata nella colonna Struttura del suo file.
- Inizia con **`%`** per trovare **testo nei file** (`%needle`) invece che nei loro
  nomi. I file che lo contengono risaltano sulla mappa, e ogni passo tra
  le righe trovate apre la scheda della dichiarazione che contiene la riga, con
  il testo selezionato. Il passo successivo sostituisce quella scheda a meno che tu non la tenga con
  `Ctrl+Enter`, la sposti o la fissi. Trova nei file (`search.inFiles`) digitato nella
  finestra della mappa avvia la stessa ricerca, e **Trova nella cartella…** su una cartella della
  mappa la avvia limitata a quella cartella; la riga di stato nomina la cartella
  cercata.

Il risultato migliore viene per primo: il nome esatto, poi le parole intere, poi le corrispondenze
parziali; un nome nelle maiuscole/minuscole che hai scritto; i sorgenti prima di test, fixture, risorse
e documentazione; il tuo codice prima del codice vendorizzato; e un `README.md` di primo livello prima di
quelli annidati. Una query di un solo carattere filtra soltanto ciò che è già sulla mappa;
scrivi almeno due caratteri per cercare nell'intero progetto. La query trova anche
le dichiarazioni nelle colonne Struttura aperte.

Mentre una query cerca, una **striscia dei risultati** sotto il campo di ricerca conta i
risultati (*3 di 49*), con i pulsanti precedente e successivo e un elenco a discesa di ogni
risultato con la sua cartella; cartelle e dichiarazioni sono contrassegnate.

| Tasto (nel campo di ricerca) | Risultato |
| --- | --- |
| `Enter` / `Shift+Enter` | Passa al risultato successivo / precedente (entrambi ricominciano dall'inizio) |
| `F3` / `Shift+F3` | Lo stesso, anche sulla mappa |
| `Ctrl+Enter` (`⌘Enter` su macOS) | Apre il risultato attuale: un file nell'editor, una dichiarazione nella sua scheda |

Alcuni limiti mantengono leggibile una ricerca ampia:

- La ricerca tiene i 2.000 risultati migliori e apre le cartelle solo dei **30
  migliori**, così una ricerca ampia non trasforma la mappa in una torre di colonne;
  passare a un risultato successivo ne apre le cartelle.
- Durante una ricerca la riga **+N altri…** di una colonna diventa **+N senza corrispondenza…**, così nessun
  risultato si nasconde dietro di essa.
- La riga di stato dice quando i risultati sono più di quelli tenuti e quando la ricerca
  non ha raggiunto l'intero progetto (elenca fino a 200.000 file, 64 livelli di
  profondità), e la striscia indica allora *parziale*.
- Quando nulla corrisponde, **Nessun file corrisponde** nomina la tua query. Mentre **Escludi
  dalla ricerca i file e le cartelle in .gitignore** (Impostazioni → Ricerca) è attiva, i file ignorati
  non vengono cercati, e Nessun file corrisponde lo dice.
- In un [progetto SSH](/docs/remote) l'host elenca i file del progetto con un solo
  comando.

**Azzerare la ricerca mantiene la tua posizione.** Premi `Escape`, la **×** del campo o
**Azzera**: la riga a cui ti ha portato la ricerca resta selezionata, con le cartelle che
portano a essa e quelle che hai aperto durante la ricerca ancora aperte. **Indietro** torna a
dov'eri prima di cercare.

## Orientarsi

**Indietro** e **Avanti** (`Alt+Left` / `Alt+Right`) scorrono i **punti**
che hai visitato: i file che hai aperto o visto in anteprima, dove è arrivata una ricerca, i reveal,
i salti dalla barra di navigazione e le righe su cui hai fatto clic, e le schede attraverso cui hai
[seguito il codice](/docs/project-map-code#following-the-code), nell'ordine in cui li hai
visitati.

- Una serie di tasti freccia è un solo passo, così Indietro torna a dove la serie era iniziata.
- La stessa cronologia risponde ai pulsanti, ad `Alt+Left` / `Alt+Right` sulla mappa,
  e ai tasti Indietro e Avanti della tua mappatura (`nav.back`, `nav.forward`) digitati in qualsiasi punto
  della finestra della mappa, schede comprese; non spostano mai l'editor.
- Una scheda torna con il cursore dove l'avevi lasciato, e una che hai chiuso
  nel frattempo si riapre a quella riga.
- Fai clic destro su uno dei due pulsanti, o esegui *Mappa del progetto: Cronologia…*
  (`projectMap.history`), per l'elenco dei punti; il punto di una scheda dice a quale
  riga si trovava.

*Mappa del progetto: Mostra il file attivo* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` in Emacs) apre la finestra della mappa, o la porta in primo piano, e seleziona il
file che stai modificando.

- Il pulsante a **mirino** dopo la barra di navigazione e ⋯ → **Mostra il file attivo**
  fanno lo stesso, e **Mostra nella mappa** in
  [Cerca ovunque](/docs/navigation#search-everywhere) lo fa per il
  file evidenziato.
- Per trovare qualsiasi altro file sulla mappa, fai clic destro sulla sua scheda dell'editor, o sul file
  nell'albero del progetto, e scegli **Mostra nella mappa**.
- Attiva **Seleziona sempre il file aperto** nel menu ⋯ perché la mappa segua
  ogni file che apri. Una mappa aperta senza nulla di selezionato parte dal file
  corrente.

Una riga mostrata, come l'arrivo di una ricerca o un passo Indietro, compare a un terzo
dall'alto con le cartelle che portano a essa (rimpicciolendo fino a non meno del 70% quando
così si vede di più), e lampeggia brevemente (non quando l'impostazione di sistema di riduzione del movimento
è attiva).

In una colonna, **scrivi le prime lettere di un nome** per saltarci; una pausa di un
secondo ricomincia, e la stessa lettera ripetuta passa alla riga successiva con quell'
iniziale. `Home` ed `End` vanno alla prima e all'ultima riga della colonna.

### Panoramica del progetto

La prima volta che la mappa mostra una cartella in una sessione (non di nuovo quando chiudi la
finestra e la riapri più tardi nella stessa sessione), una scheda **Panoramica del progetto** mostra
il suo README, il sistema di build e i moduli, i linguaggi, le cartelle di primo livello con il numero di
file, i probabili punti di ingresso, e dove si trovano test e documentazione. Fai clic su uno qualsiasi
di essi per vederlo sulla mappa.

- Si apre prima della colonna del progetto, nel verso della mappa (a sinistra,
  a destra, sopra o sotto), e la mappa si sposta di lato quanto basta per farle
  spazio.
- I suoi **−** e **+** rimpiccioliscono o ingrandiscono il testo, come quelli di una scheda di file, e
  la panoramica successiva si apre alla stessa dimensione.
- Riaprila da ⋯ → **Panoramica del progetto**; non conta tra le otto
  schede.

Le cartelle dei moduli portano un piccolo badge a forma di pacchetto, e il suggerimento di una cartella ne indica il
percorso relativo al progetto e quante cartelle e file contiene.

### Cosa ricorda la mappa

**La mappa ricorda la tua esplorazione** di un progetto locale tra un riavvio e l'altro: le
cartelle che hai aperto, la riga selezionata, Indietro e Avanti, lo zoom e lo spostamento della vista, e le
schede di codice che avevi aperte, con posizione, dimensione, colonna Struttura, cursore e
posizione di scorrimento. Le risposte chieste da una scheda (riferimenti, chiamanti, una
definizione e il resto) tornano con i loro collegamenti e il loro elenco **+N altri…**,
senza interrogare di nuovo il language server.

Tutto questo viene salvato pochi istanti dopo ogni cambiamento, quindi sopravvive anche a un crash. Ritorna
la prima volta che la mappa mostra di nuovo quella cartella; ciò che è stato eliminato
nel frattempo viene scartato. Le schede di nota non vengono conservate. Per tenere una vista a cui
vuoi tornare di proposito, salvala come [vista di lavoro](/docs/project-map-review#working-sets).

## Altro sulla Mappa del progetto

- [Mappa del progetto: leggere il codice](/docs/project-map-code): la struttura di un file sulla mappa, leggere il codice nelle schede, seguire definizioni, chiamanti e test, gerarchie, problemi e il debugger.
- [Mappa del progetto: note, modifiche e percorsi](/docs/project-map-review): note sulle schede, modifiche recenti e responsabili, revisione delle modifiche, dipendenze e metriche, viste di lavoro, percorsi, cartelle grandi ed esportazione della mappa.
