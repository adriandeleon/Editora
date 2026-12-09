---
title: "Mappa del progetto: leggere il codice"
description: "La struttura di un file sulla mappa, leggere il codice nelle schede, seguire definizioni, chiamanti e test, gerarchie, problemi e il debugger."
source: 0c5e8092f569
---

Parte della [Mappa del progetto](/docs/project-map): ciò che la mappa mostra dentro un file, e le schede che ne leggono e seguono il codice.

## Struttura dei file

Un file il cui linguaggio la finestra strumenti **Struttura** sa riassumere (Java, Python,
JavaScript e TypeScript, Go, Kotlin, titoli Markdown, Typst, richieste `.http`,
Clojure, YAML, Dockerfile, Makefile, pom di Maven e altri) ha un'**icona
Struttura**, tre linee a gradini, subito prima del suo occhio. Fai clic su di essa per aprire una
**colonna della struttura** accanto al file: le sue dichiarazioni, nell'ordine in cui sono
scritte, come le elenca la finestra strumenti Struttura.

- Una dichiarazione che ne contiene altre, come i membri di una classe o le
  sottosezioni di un titolo, ha la sua freccia e apre un'ulteriore colonna, come una cartella.
- Un file con una sola classe di primo livello apre subito i membri di quella classe.
- Fai di nuovo clic sull'icona, o sulla **×** della colonna, per chiuderla.

**Fai clic su una dichiarazione** per aprire una scheda di anteprima con **solo le sue righe**: il suo blocco,
con il commento di documentazione e le annotazioni scritte sopra. I suoi numeri di riga sono
quelli del file, nell'ambra che l'editor usa per un file ristretto, e il titolo della scheda
nomina la dichiarazione con i tipi dei parametri, per esempio
*App.java › add(int, int)*, così gli overload si distinguono facilmente. Nella scheda:

- **Apri** apre il file ristretto al blocco della dichiarazione.
- **Apri ristretto**, nel menu contestuale della scheda, fa lo stesso, come fa
  l'interruttore [Restringi al blocco](/docs/editing#the-emacs-editing-model)
  della finestra strumenti Struttura.

Il menu contestuale di una riga di dichiarazione ha **Anteprima**, **Apri alla
dichiarazione** e **Apri ristretto**; poi le domande della mappa su di essa (Mostra i
riferimenti, i chiamanti, i chiamati, le implementazioni, i supertipi o i sottotipi come schede,
Vai alla definizione del tipo, Vai al metodo padre, **Mostra gerarchia delle chiamate**, **Mostra gerarchia
dei tipi** e **Grafo dei simboli**, vedi [Seguire il codice](#following-the-code));
**Nell’editor** ▸; e **Test / soggetto correlato**, **Cronologia della dichiarazione** e
**Mostra cronologia Git del file**.

**Conteggi d'uso.** La riga di un metodo, di una classe o di un campo, nelle colonne Struttura della mappa
e in quella di una scheda, dice quante volte è usato (*12 usi*, *nessun uso*), come fa il
code lens dell'editor. I conteggi vengono da un language server già in esecuzione
per il file (la mappa non ne avvia mai uno), e si aggiornano un momento dopo che
smetti di scrivere. Senza un server una riga non mostra alcun conteggio.

**Indicatori di override.** Una volta noto il conteggio di una riga, allo stesso server si chiede
se il metodo o il tipo sovrascrive o estende qualcosa (**↑**) e se
è sovrascritto, implementato o esteso altrove (**↓**), come li segna il margine
di IntelliJ; le frecce stanno prima del conteggio, e il suggerimento della riga dice
quale. Vai al metodo padre e Mostra le implementazioni come schede nel menu della riga
ci portano. Si chiede solo di metodi, funzioni e tipi, i primi 40 di un
file.

I pulsanti **‹ ›** di una scheda di dichiarazione, o `Alt+Page Up` / `Alt+Page Down`, mostrano
la dichiarazione precedente o successiva dello stesso file nella stessa scheda. **Mostra nella
struttura**, nel sottomenu **Scheda** ▸ del menu della scheda, seleziona la dichiarazione nella
colonna Struttura del file, aprendo la colonna se è chiusa.

Più dichiarazioni di un file possono essere aperte fianco a fianco, entro il
limite di otto schede. Le colonne e le schede seguono le tue modifiche:

- Una scheda segue la sua dichiarazione quando le righe sopra di essa si spostano o la sua firma
  cambia. Una scheda la cui dichiarazione è stata rimossa mantiene le sue ultime righe e lo
  dice.
- Un file aperto in una scheda dell'editor viene letto dal suo testo non salvato, usando
  i simboli del language server quando la finestra strumenti Struttura li ha.
- Quando un language server è già in esecuzione per il linguaggio di un file, le
  colonne Struttura usano la sua struttura anche per i file che non hai aperto. La mappa
  non avvia mai un server per questo, e usa la propria struttura quando nessuno è
  in esecuzione.
- Un file chiuso viene riletto quando cambia sul disco.

Le colonne Struttura sono incluse quando la mappa viene stampata, e non vengono
ricordate quando Editora si riavvia.

Le strutture seguono le convenzioni del linguaggio, qui e nella finestra strumenti
Struttura:

- I file **Go** sono elencati come li elenca gopls: i metodi per ricevitore
  (`(*Kubelet).Run`) sotto il loro tipo, i campi delle struct, i metodi delle interfacce e le
  costanti, quella tipizzata sotto il suo tipo. Gli elenchi di parametri appaiono come `(…)`.
- I campi **Java** sono elencati, e una classe Java o Kotlin la cui intestazione va a capo su
  una riga `extends` o `implements` contiene comunque i suoi membri. Le annotazioni Kotlin
  non sono elencate come tipi.
- Gli **script Gradle Kotlin** (`*.gradle.kts`) elencano i loro blocchi `plugins`,
  `dependencies` e dei task.
- La scheda di una chiave **YAML** mostra il suo intero blocco o elenco. I **Dockerfile** sono
  strutturati per fase di build, e un target di **Makefile** definito in più rami
  è etichettato per riga e include la sua ricetta. Anche i membri di una riga, le regole CSS e
  una richiesta `.http` con intestazioni e corpo sono elencati.

Una colonna della struttura legge file fino a **4 MB**, quindi anche un file sorgente molto grande
elenca tutte le sue dichiarazioni, e una scheda di dichiarazione mostra le proprie righe anche
oltre il limite di visualizzazione della scheda del file intero. Un file più grande dice che è stato
strutturato solo il suo inizio.

### La colonna Struttura di una scheda

**Anche una scheda di anteprima ha una colonna Struttura.** Quando il file della scheda si può
strutturare, la sua barra del titolo ha un pulsante **Struttura**, prima di **Note**. Attacca
le dichiarazioni del file accanto alla scheda come elenco rientrato, colorato come lo
colora l'editor.

La colonna appartiene alla scheda: funziona anche quando la riga del file è filtrata
o fuori dalla mappa per lo scorrimento, si sposta, si ingrandisce e si chiude con la scheda, e non
conta tra le otto schede. Sta sempre a destra della scheda, così le
dichiarazioni proseguono la lettura del codice; aperta su una scheda vicina al bordo destro, la
scheda prima si sposta a sinistra per farle spazio. È larga solo quanto serve alle righe che
puoi vedere, da 200 a 360 pixel, così un nome lungo dentro una riga chiusa non
la allarga; aprire o chiudere una riga la riadatta.

- **Fai clic su una dichiarazione**, o premi `Enter` su di essa, per aprirla in una scheda
  propria, a destra della colonna, all'altezza della sua riga e collegata a essa. Quando lì non
  c'è spazio, la scheda del file si sposta a sinistra per farne.
- **Shift+clic** o `Shift+Enter` fanno invece scorrere la scheda del file fino alla dichiarazione
  e ne evidenziano le righe.
- Una scheda di dichiarazione segue la colonna Struttura da cui l'hai aperta per ultima. Se
  è aperta anche la colonna Struttura del file sulla mappa, fare clic sulla stessa
  dichiarazione lì sposta la sua scheda accanto a quella colonna, con il suo connettore da quella
  riga; farci clic nella colonna della scheda la riporta indietro. Una scheda fissata resta
  dov'è, e si sposta solo il suo connettore.
- Da tastiera, il tasto della finestra strumenti Struttura (`Alt+7` nelle mappature Emacs e
  IntelliJ, `⌘7` in IntelliJ su macOS) o **Scheda** ▸ **Mostra la struttura di questa
  anteprima** nel menu della scheda apre la colonna e vi porta la
  tastiera; lo stesso tasto torna alla scheda. Le frecce e `C-n`,
  `C-p`, `C-f` e `C-b` si muovono nella colonna, il suo menu contestuale è quello di una
  riga di dichiarazione, e `Escape` o la sua **×** la tolgono.

## Leggere il codice in una scheda

Una scheda di codice si legge come l'editor. Mostra l'evidenziazione semantica e gli
inlay hint del language server, e fissa in alto le intestazioni della classe o del metodo
in cui hai fatto scorrere il testo, come fa lo [scorrimento fisso](/docs/code-navigation#sticky-scroll);
ognuno segue la sua impostazione dell'editor.

- **Il margine.** Accanto a ogni numero di riga una scheda mostra il breakpoint,
  il segnalibro e la barra delle modifiche Git della riga, e un **▶** su un test JUnit o su un metodo Java `main`
  che lo esegue, come fa il margine dell'editor. Ogni colonna compare solo
  quando il file ha qualcosa da mostrarvi, e una scheda di dichiarazione segna le
  righe proprie del file.
- **Breakpoint.** Fai clic nella colonna dei breakpoint per impostare o rimuovere un
  breakpoint, che il file sia aperto in una scheda dell'editor o no; una sessione di debug in esecuzione
  viene informata subito. *Mappa del progetto: Attiva o disattiva il breakpoint nella scheda*
  (`projectMap.cardToggleBreakpoint`) ed *Esegui dal margine della scheda*
  (`projectMap.cardRun`) fanno lo stesso alla riga del cursore.
- **Problemi.** Mentre un language server è in esecuzione per il file, una scheda sottolinea
  i suoi errori e avvisi come fa l'editor, e la sua riga di stato li conta;
  una scheda di dichiarazione mostra solo quelli della sua dichiarazione. Tieni il mouse sul testo
  per vedere i problemi in quel punto e, su un nome, la sua documentazione.
- **Spostarsi.** I tasti della tua mappatura muovono il cursore della scheda, mai quello
  dell'editor. Vai alla riga (`nav.goToLine`) apre una piccola barra sotto il titolo
  della scheda, numerata come il file numera le sue righe, così una scheda di dichiarazione mantiene
  i numeri di riga del suo file; anche la parentesi corrispondente e Inizio / Fine della definizione
  funzionano.
- **Compressione.** Una scheda comprime il codice come fa l'editor, per mostrare più di un file: il
  margine ha le frecce dell'editor (▾ aperto, ▸ compresso; fai clic su una per alternare il suo
  blocco), e i tasti Attiva/disattiva compressione, Comprimi, Espandi, Comprimi tutto ed Espandi tutto
  della tua mappatura agiscono sulla scheda (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Comprimi i corpi** (il menu della scheda, o Comprimi
  tutto) comprime i corpi — i metodi di una classe, le funzioni di uno script — e lascia
  aperta la dichiarazione che li contiene, così ciò che resta è la forma del codice;
  **Espandi tutto** li riapre. Un arresto del debugger dentro un corpo compresso apre
  quella compressione.
- **Salti.** In una scheda di file, `Alt+Page Up` / `Alt+Page Down` spostano il cursore
  alla dichiarazione prima o dopo di esso. Problema successivo e Problema precedente
  (`lsp.nextProblem`, `lsp.previousProblem`) scorrono i problemi della scheda.
  Quando il cursore è su un nome, gli altri usi del nome nella scheda vengono evidenziati.
- **Copiare.** I tasti Copia e Seleziona tutto della tua mappatura (`M-w` e `C-x h` in
  Emacs, Ctrl+C e Ctrl+A (⌘C, ⌘A) nelle altre) funzionano in una scheda. **Copia** nel menu della scheda copia la
  selezione, o l'intero testo (**Copia tutto**) quando non c'è nulla di selezionato.

**Il menu contestuale della scheda** contiene, in ordine:

- Copia, Seleziona tutto, **Cerca nella scheda…** e **Vai alla riga…**, poi **Comprimi
  i corpi** ed **Espandi tutto** quando il testo della scheda si può comprimere (una scheda di dichiarazione
  mette **Apri ristretto** per primo);
- le domande sul codice: **Vai alla definizione** e **Mostra i riferimenti come schede**, un
  sottomenu **Naviga** ▸ (Vai alla dichiarazione, Vai alla definizione del tipo, Mostra le
  implementazioni come schede, Vai al metodo padre), un sottomenu **Gerarchia** ▸
  (Mostra i chiamanti, i chiamati, i supertipi e i sottotipi come schede, Mostra gerarchia delle
  chiamate, Mostra gerarchia dei tipi e Grafo dei simboli), **Documentazione rapida** e
  **Nell’editor** ▸;
- **Test / soggetto correlato**, **Dipendenze**, un sottomenu **Git** ▸
  (Cronologia della dichiarazione, Mostra cronologia Git del file, Annota, Copia permalink), Aggiungi
  segnalibro e Aggiungi nota;
- un sottomenu **Scheda** ▸ (la colonna Struttura della scheda, Dichiarazione precedente e
  successiva, Mostra nella struttura, Fissa la scheda, Sposta in uno spazio libero).

Una voce a cui il linguaggio del file non sa rispondere, come Mostra i chiamanti in un `pom.xml`,
è in grigio, e il suo suggerimento dice perché.

## Seguire il codice

La navigazione del codice dell'editor funziona dentro le schede della mappa e risponde con schede
accanto a esse, senza lasciare la mappa: Vai alla definizione (e Anteprima definizione),
Vai alla dichiarazione, Vai alla definizione del tipo, Vai all’implementazione, Vai al metodo
padre, Trova utilizzi, Gerarchia delle chiamate e Gerarchia dei tipi.

- **Chiedi** digitando i tasti della tua mappatura in una scheda (`lsp.gotoDefinition`,
  `lsp.findReferences` e gli altri), dal menu di una scheda o di una riga di dichiarazione,
  o facendo `Ctrl`+clic (`⌘`+clic su macOS) su un nome. Con una riga di dichiarazione
  selezionata, gli stessi tasti chiedono di quella dichiarazione.
- **Le risposte** sono schede, ciascuna unita alla scheda da cui proviene da un connettore
  con etichetta (*definizione*, *implementa*, *estende*, *chiama*…). La tastiera segue una
  definizione fino alla sua scheda, e [Indietro e Avanti](/docs/project-map#finding-your-way) si spostano
  tra le schede che hai seguito.
- **Documentazione rapida** (`lsp.hover`) mostra l'hover del language server sopra
  una scheda. **Tieni come scheda**, sotto la documentazione, la tiene sulla mappa come scheda
  Documentazione accanto al codice, così resta in vista mentre continui a leggere;
  **Tieni la documentazione come scheda** nel menu della scheda
  (`projectMap.keepDocumentation`) fa lo stesso in un solo passo. È aperta una sola
  scheda Documentazione alla volta: tenere la documentazione di un altro nome
  la riempie. Escape o la sua × la chiude.
- **Chi risponde.** Risponde un language server già in esecuzione per il linguaggio,
  anche per i file senza una scheda dell'editor, e l'editor resta dov'è.
  Senza un server, Vai alla definizione trova le dichiarazioni di quel nome.
- **Una scheda per una catena di passi.** Come una
  [scheda di anteprima](/docs/code-navigation#preview-tabs) dell'editor, una scheda aperta da Vai alla
  definizione, alla dichiarazione, alla definizione del tipo o al metodo padre è un'anteprima, con
  il titolo in corsivo. Il Vai a successivo da essa si apre dove stava e
  la sostituisce, così una catena di passi tiene in vista una sola scheda. Fissa, trascina o ridimensiona
  un'anteprima per tenerla.
- **Dentro le librerie.** In un progetto Java, una definizione, un chiamante o un supertipo nel
  JDK o in una dipendenza apre il sorgente di quella classe come scheda, come fanno le schede
  di libreria dell'editor. È evidenziata, strutturata e ricercabile come qualsiasi altra
  scheda, e dice che è sorgente di libreria; il suo **Apri** apre la scheda di libreria
  dell'editor per quella classe.
- **Nell’editor** ▸, nel menu di una scheda e di una riga di dichiarazione, esegue invece Vai alla
  definizione, Trova utilizzi, Vai all’implementazione, Gerarchia dei tipi e Gerarchia delle
  chiamate nell'editor, in quel punto, portando in primo piano la finestra
  dell'editor.
- **Vai al file e Vai al simbolo.** Digitati nella finestra della mappa, il cercatore di file
  (`file.find` o `nav.gotoFile`; `Ctrl+P` in VS Code, `Ctrl+Shift+N` in IntelliJ, `C-x C-f` in
  Emacs) e Vai al simbolo nell'area di lavoro (`lsp.gotoSymbol`) si aprono sopra la mappa, e
  ciò che scegli si apre lì come scheda, con il nome selezionato. Il cercatore parte dalla
  cartella della scheda in cui sei, Vai al simbolo interroga il language
  server di quella scheda, e Indietro torna alla scheda da cui sei arrivato. Senza un language
  server, Vai al simbolo avvia invece una ricerca `@name` nella mappa.

### Chiamanti, riferimenti e chiamati come schede

Per vedere dove è usata una dichiarazione, fai clic destro su di essa, o su un nome in una scheda, e
scegli **Mostra i chiamanti come schede**, **Mostra i riferimenti come schede**, **Mostra le
implementazioni come schede** o **Mostra i sottotipi come schede**. **Mostra i chiamati come
schede** (`projectMap.showCallees`, che puoi associare a un tasto) apre una scheda per
ogni dichiarazione chiamata dalla funzione, dalla gerarchia delle chiamate del language server,
con il numero di punti di chiamata sul suo connettore.

- I punti trovati si aprono come schede intorno a essa, ciascuno unito a essa da un connettore che
  dice come: *chiama*, *riferimento* o *per nome*. Ciascuno si apre alla chiamata o all'uso,
  con il nome selezionato.
- Se ne aprono fino a sei (due in meno di ⋯ → **Massimo di schede aperte**), prima il codice più vicino alla dichiarazione e per ultimi i test, e un
  pulsante **+N altri** sulla scheda contiene il resto. Quando le schede fissate non lasciano spazio,
  anche i punti rimasti vanno sotto il pulsante, e la riga di stato lo dice.
- Chiudere la scheda da cui hai chiesto chiude le schede che ha aperto, tranne quelle
  fissate, e spostarla su un'altra dichiarazione chiude la sua domanda.
- Senza un server in esecuzione, o quando fallisce o non risponde in tempo, Editora
  cerca invece il nome nei file del progetto: quei connettori sono tratteggiati e
  dicono *per nome*, e la riga di stato dice perché.

Il pulsante **+N altri** apre accanto alla scheda un elenco con **ogni punto**,
raggruppato per file, ciascuno con il testo della sua riga; i punti che hanno una scheda sono
segnati. Scrivi per filtrare per file o testo, e deseleziona **Test** per escludere i file e le
cartelle di test. `Enter` o un doppio clic apre un punto come scheda proprio a quella
riga. *Mappa del progetto: Mostra tutti i punti* (`projectMap.allPlaces`) apre
l'elenco da tastiera.

### Test, cronologia e cartelle

- **Test / soggetto correlato**, nel menu della riga di un file e di una scheda, trova il
  test del file, o la classe testata da un test, e la mostra sulla mappa; quando ce ne
  sono diversi ne scegli uno.
- **Mostra cronologia Git del file** nel sottomenu **Git** ▸ di una scheda mostra il log del file. Il
  menu di una cartella ha Git ▸ **Mostra cronologia Git**, il
  [log Git](/docs/git#git-log) di quella cartella.
- **Trova nella cartella…**, nel menu di una cartella, cerca nel testo della cartella sulla
  mappa (vedi [Cercare nella mappa](/docs/project-map#searching-the-map)); nell'albero del progetto
  apre [Trova nei file](/docs/navigation#find-in-files) su quella cartella.

## Gerarchie e il Grafo dei simboli

**Mostra gerarchia delle chiamate** e **Mostra gerarchia dei tipi**, nel menu di una scheda o di una
riga di dichiarazione, o Gerarchia delle chiamate e Gerarchia dei tipi digitati lì
(`lsp.callHierarchy`, `lsp.typeHierarchy`), aprono un **albero** accanto alla scheda.
Parte dai chiamanti (o, per un tipo, dai suoi sottotipi); apri una riga per vedere i
suoi chiamanti, un livello alla volta, in profondità quanto vuoi.

- Funziona con un language server e, per i chiamanti, anche senza, confrontando
  i nomi.
- Una funzione che chiama se stessa attraverso altre è segnata *(ricorsivo)* invece
  di ripetersi all'infinito.
- Il pulsante **⇄** (`projectMap.hierarchyFlip`) gira l'albero nell'altro senso:
  chiamanti ⇄ chiamati, sottotipi ⇄ supertipi.
- `Enter` o un doppio clic apre la dichiarazione di quella riga come scheda, e Indietro
  torna dov'eri; `Escape` chiude l'albero.

**Grafo dei simboli** (`projectMap.showSymbolGraph`), nel menu di una scheda o di una
riga di dichiarazione, apre una scheda con il metodo o la classe al centro: ciò che lo chiama
a sinistra, ciò che chiama a destra, i tipi che estende o implementa
sopra, e quelli che lo estendono o implementano sotto. `Enter` su uno qualsiasi di essi
sposta lì il grafo (**Mostra il suo grafo**), così puoi percorrere il codice;
`Backspace` torna indietro. Premi il centro, o scegli **Apri come scheda**, per aprire la sua
scheda. È aperta una sola scheda Grafo dei simboli alla volta.

## Problemi sulla mappa

I file con errori o avvisi, e le cartelle che li contengono, sono segnati sulla
mappa con un punto rosso o ambra e con i nomi colorati, come li elenca la finestra Problemi;
il loro suggerimento dice quanti sono. Il pulsante **Problemi** nella riga dei filtri
(`projectMap.filterProblems`) li evidenzia. Problema successivo e Problema precedente
(`lsp.nextProblem`, `lsp.previousProblem`) digitati sulla mappa scorrono i
problemi dell'intero progetto, aprendo la scheda di ciascuno; digitati in una scheda scorrono
prima i problemi di quella scheda.

## Spiegare con l'IA

Con un [provider di IA](/docs/ai) configurato, **Spiega con l’IA** nel menu di una scheda di codice
(`projectMap.explainWithAi`) invia il codice mostrato dalla scheda — un file intero,
o le righe di una dichiarazione — e la spiegazione arriva in streaming nella
scheda Documentazione accanto, intitolata *Spiegazione*, con il provider e il modello
alla fine. **Spiega la cartella con l’IA** nel menu della riga di una cartella
(`projectMap.explainFolderWithAi`) invia l'elenco della cartella e i primi
16 KB del suo README di testo (un `README.pdf` o un'immagine sono esclusi) e spiega
a cosa serve la cartella. I segreti in ciò che viene inviato vengono prima nascosti, come fanno le
[azioni IA](/docs/ai#what-leaves-your-machine). Senza un provider entrambe le voci sono in grigio
e dicono perché. Un file cifrato non viene mai inviato.

## Copertura dei test sulla mappa

Mentre la [copertura del codice](/docs/test-runner#code-coverage) è attiva e viene trovato un report,
ogni file e cartella della mappa di cui parla il report ha una sottile
striscia lungo il bordo superiore: verde per la quota delle sue righe eseguite dai test, rossa
per il resto. Una cartella somma i file sottostanti. Il suggerimento indica la
percentuale e il numero di righe, come fa la barra di stato per il file attivo. Il
margine di una scheda ha la striscia di copertura dell'editor accanto ai numeri di riga, sbiadita
come la sbiadisce l'editor quando il file è cambiato dopo il report. Sulla riga selezionata
la parte "eseguita" della striscia e il punto dei TODO sono disegnati nel colore del testo della riga,
così si vedono ancora sul colore d'accento. La mappa
trova i file del report nel progetto stesso (un report JaCoCo li nomina per
pacchetto), escludendo ciò che `.gitignore` esclude, e segue un nuovo report.

## TODO sulla mappa

I file con commenti TODO, e le cartelle che li contengono, hanno un piccolo punto
nel colore d'accento sull'angolo superiore della loro icona; il loro suggerimento dice quanti sono. Sono i
risultati della [finestra TODO](/docs/todo): la mappa analizza l'intero progetto quando viene
mostrata, e un momento dopo che un file al suo interno viene salvato, creato o eliminato rilegge
solo i file delle cartelle che sono cambiate. La finestra TODO, quando è aperta,
mostra la stessa risposta, e il suo Aggiorna analizza di nuovo l'intero progetto. Il pulsante **TODO** nella
riga dei filtri (`projectMap.filterTodos`) li evidenzia. TODO successivo e TODO
precedente (`todo.next`, `todo.previous`) digitati sulla mappa scorrono i TODO
dell'intero progetto, aprendo la scheda di ciascuno, e la riga di stato mostra la riga
del TODO. Con l'evidenziazione dei TODO disattivata, la mappa non ne segna nessuno.

## Bean Spring sulla mappa

In un progetto [Spring Boot](/docs/spring-boot), i file che dichiarano bean Spring
hanno un piccolo punto verde sull'angolo inferiore sinistro della loro icona. Il suggerimento di un file nomina
i suoi bean per stereotipo, come `@Controller OrderController (GET /orders)`.
Il suggerimento di una cartella dice quanti bean contiene. Il pulsante **Spring** nella
riga dei filtri (`projectMap.filterSpring`) li evidenzia. Compare solo quando il
progetto ha dei bean.

Con **Mostra dipendenze della selezione** attiva, i file a cui un bean è collegato
contano come usati, e i file i cui bean lo iniettano contano come utilizzatori. Spring collega
per tipo, quindi contano anche l'implementazione di un'interfaccia iniettata e una classe nello stesso
pacchetto, senza import.

I bean vengono dall'indice del server Spring Boot. La mappa li chiede quando
viene mostrata, un momento dopo che un file al suo interno viene salvato, creato o eliminato, e
ogni volta che il server dice che il suo indice del progetto è cambiato: una volta che ha letto
il progetto, e dopo ogni file Java che salvi. Chiede solo a un server già
in esecuzione per il progetto, quindi finché non è aperto nessun file Java del progetto, nulla
viene segnato; i bean compaiono quando ne è aperto uno e il server ha letto il
progetto.

## Seguire il debugger

Quando una sessione di debug si mette in pausa mentre la finestra della mappa è aperta, la mappa apre la scheda
del metodo in cui si è fermata, segna la riga con la riga di esecuzione ambra
e la freccia dell'editor (rosse su un'eccezione), e mostra lo **Stack delle chiamate** accanto.

- Fai clic su un frame lì, o premi `Enter`, per mostrarlo nel debugger; la scheda
  lo segue.
- Con **Mostra i chiamanti come schede** disattivata, ogni passo sostituisce la scheda di arresto dove
  stava, a meno che tu non l'abbia fissata, spostata o ridimensionata.
- La mappa si sposta fino alla scheda ma lascia la tastiera dov'è.
- Anche i metodi che l'hanno chiamato ricevono una scheda, fino a quattro frame del tuo progetto:
  ciascuna si apre accanto alla scheda del metodo che ha chiamato, con la sua chiamata segnata in grigio,
  e una freccia verso quella scheda (tratteggiata quando in mezzo c'è codice di libreria).
- La scheda di ogni frame mostra i valori delle sue variabili locali alla fine delle sue
  righe, come fa l'editor durante la pausa.
- Una scheda lasciata indietro da un passo resta come *arresto precedente*: attenuata, con una
  cornice tratteggiata, la sua riga grigia e i suoi valori com'erano allora. Restano gli ultimi
  tre; uno più vecchio si chiude a meno che tu non l'abbia fissato, spostato o ridimensionato.
- Una ripresa toglie i segni e i valori attivi; gli arresti precedenti restano. Quando la
  sessione termina (Stop, o il programma esce), se ne vanno anche i suoi arresti precedenti e le
  schede dei chiamanti.
- Disattiva le schede dei chiamanti con ⋯ → **Mostra i chiamanti come schede**
  (`projectMap.toggleCallerCards`).
- Disattiva tutto con ⋯ → **Segui il debugger**
  (`projectMap.toggleFollowDebugger`). Entrambe le scelte vengono ricordate per
  area di lavoro.

I breakpoint impostati dal margine di una scheda sono descritti in
[Leggere il codice in una scheda](#reading-code-in-a-card).
