---
title: Thread, cronologia e memoria
description: "Cronologia di debug, la vista Thread, i dump dei thread, gli stack paralleli, il disassemblato e la memoria, i sorgenti caricati e il codice senza un file."
source: 575ac7a824dc
---

Fa parte di [Debug](/docs/debugging), che avvia una sessione, descrive la finestra Debug ed elenca ogni comando del debugger.

Queste viste mostrano una sessione da altri lati: le sue soste precedenti, tutti i thread
insieme, e il codice e la memoria sotto il sorgente.

## Cronologia di debug

La finestra Debug conserva ogni sosta di una sessione così com'era mostrata: lo stack delle chiamate,
i valori che hai guardato in Variabili, le tue espressioni di controllo, i valori in linea e i
valori fissati. Dopo che il programma è andato avanti, puoi tornare a una sosta precedente
e rileggerli. Editora conserva le soste da sé e non chiede nulla al debugger,
quindi funziona con il debugger di ogni linguaggio.

- **Indietro** e **Avanti**, i pulsanti ‹ e › nella barra degli strumenti della finestra Debug
  (o **Debug: Indietro (cronologia)** e **Debug: Avanti (cronologia)**), vanno alla sosta prima o dopo
  quella mostrata.
- **Debug: Mostra cronologia…** (`debug.showHistory`) elenca le soste, ciascuna con
  il suo numero, l'ora, il motivo della sosta e il punto. Scegline una per tornarci.

![L'elenco della Cronologia di debug: Sosta 7, breakpoint, main.checkout — shelf.go:46, poi le Soste da 6 a 1, ciascuna un breakpoint in main.checkout in shelf.go:42, con l'ora di ogni sosta](/screenshots/docs/debug-history-list.png "Debug: Mostra cronologia… elenca le soste della sessione, dalla più recente.")

Una sosta precedente viene mostrata in sola lettura. Un banner sopra la finestra Debug dice quale
sosta è, quando e dove si è fermato il programma, e che i valori sono quelli di allora;
il suo pulsante **Torna alla sosta attuale** riporta al programma com'è adesso.
Lo stack delle chiamate e i valori della sosta riempiono la finestra Debug, i valori cambiati
rispetto alla sosta precedente sono [evidenziati](/docs/debugging-values#inspecting-values) come al solito, e
l'editor segna in grigio la riga della sosta, con i suoi valori in linea e fissati. Passare il mouse
su un nome lì non valuta nulla. Andare avanti dall'ultima sosta, un passo, Continua o
una nuova sosta riportano anch'essi alla sosta attuale.

![shelf.go durante una sessione di debug Go, mostrato alla sosta 4 di 7: la riga 42, total += subtotal, è segnata in grigio con i suoi valori in linea, total: 19.919 e subtotal: 4.8; la finestra Debug sotto ha il banner Sosta 4 alle 22:33:59, breakpoint: main.checkout (shelf.go:42). Valori di allora; il programma è andato avanti, con un link Torna alla sosta attuale, lo stack delle chiamate in main.checkout, Variabili con i valori cambiati dalla sosta 3 evidenziati, e la console che elenca da Sosta 1 registrata a Sosta 6 registrata](/screenshots/docs/debug-history.png "Una sosta precedente, riletta dalla Cronologia di debug: un breakpoint di registrazione ha conservato sei soste mentre il programma andava avanti.")

Vengono conservati solo i valori recuperati mentre la sosta era attuale. Una riga che nessuno
ha espanso in quella sosta dice *(non aperto in quella sosta)*, perché i suoi figli
non sono mai stati chiesti e il programma è andato avanti.

**Mostra cronologia del valore**, nel menu contestuale di una riga di Variabili o di Espressioni di controllo
(`debug.selectedValueHistory`), elenca il valore di quella riga a ogni sosta conservata dello stesso frame e segna quelle
in cui è cambiato. Scegline una per tornare a quella sosta. In una sosta precedente, il menu
ha anche Copia valore e Copia nome, dato che lì non si può cambiare nulla.

Le soste sono conservate solo in memoria, mai su disco. Una sessione ne conserva 200 per
impostazione predefinita e dimentica le più vecchie oltre quel numero; **Soste conservate** in **Impostazioni →
Debug → Cronologia** lo imposta su Disattivato, 50, 200, 1.000 o 5.000. Una nuova sessione
inizia con una cronologia vuota, ma dopo la fine del programma puoi ancora leggere le
soste dell'ultima sessione finché non avvii la successiva.
I [breakpoint di registrazione](/docs/debugging-breakpoints#recording-breakpoints) aggiungono soste alla cronologia
senza fermare il programma.

## Vista Thread

Lo stack delle chiamate mostra un thread alla volta, quello scelto nel menu a discesa dei thread
sopra di esso (**Debug: Scegli il thread…**, `debug.chooseThread`, lo apre
dalla tastiera). L'interruttore **Thread** accanto a quel menu a discesa
(`debug.toggleThreadsView`) sostituisce i frame e il menu a discesa con tutti i
thread del programma. **Debug: Thread**
(`debug.threads`, anche in **Esegui ▸ Debugger**) apre la finestra Debug su di essa.
Spegni l'interruttore per rivedere i frame.

Ogni riga indica un thread e il suo stato: **In esecuzione**, oppure sospeso e perché:

- **Sospeso su un breakpoint**
- **Sospeso dopo un passo**
- **Sospeso su un'eccezione**
- **In pausa**
- **Sospeso all'avvio**
- **Sospeso all'ingresso in un metodo**
- **Sospeso su un accesso a un campo**

Il thread a schermo, di cui la finestra Debug mostra frame e variabili, è in
grassetto e segnato con ▶. I thread di servizio della JVM stessa vengono omessi, a meno che uno
di essi non sia sospeso.

Fai clic destro su un thread per agire solo su di esso:

- **Metti in pausa il thread** (`debug.pauseSelectedThread`), su un thread in esecuzione, sospende solo quel thread; gli altri
  continuano a girare. La sua sosta viene mostrata, come ogni sosta.
- **Riprendi il thread** (`debug.resumeSelectedThread`), su un thread sospeso, riprende solo quel thread; gli
  altri restano sospesi. Se era il thread a schermo, viene mostrato il successivo thread
  sospeso.
- **Mostra lo stack** (`debug.showSelectedThreadFrames`), su un thread sospeso, spegne l'interruttore e mostra lo
  stack delle chiamate e le variabili di quel thread. Enter o un doppio clic sulla riga fa lo
  stesso.
- **Termina il thread** (`debug.terminateSelectedThread`) termina solo quel thread, dopo una domanda che lo nomina,
  perché non si può annullare; il programma prosegue senza di esso. C'è solo con un debugger che può terminare un
  singolo thread, come CodeLLDB, netcoredbg o il debugger JavaScript per un worker. GDB non può.

L'elenco segue ogni sosta e ogni Continua, e i thread che iniziano o finiscono mentre
il programma gira lo aggiornano.

Con Python (debugpy), Metti in pausa il thread e Riprendi il thread mettono in pausa o riprendono l'intero
programma, non un singolo thread.

## Dump dei thread

**Debug: Dump dei thread** (`debug.threadDump`, anche in **Esegui ▸ Debugger** e nei
menu contestuali della [vista Thread](#threads-view) e dello stack delle chiamate)
mostra ogni thread del programma con il suo stack delle chiamate, in una finestra propria,
come fa Get Thread Dump di IntelliJ IDEA. I thread sono elencati a sinistra
con il loro stato, prima il thread a schermo; lo stack delle chiamate di quello selezionato è
a destra.

Funziona anche su un programma in esecuzione: Editora lo mette in pausa per un istante, prende il
dump e lo lascia proseguire, senza spostare l'editor dove si trovava. È questo il
modo di vedere cosa sta facendo un programma bloccato. Su un programma in pausa, il dump è
quello della sosta.

- **Unisci stack identici**, attivo per impostazione predefinita, mette i thread i cui stack sono
  uguali in una sola riga, come *worker-0 e altri 19*, così venti worker di un pool
  in attesa nello stesso punto si leggono come uno.
- Il campo **Filtra thread e frame** trova un thread per nome o per il testo di un
  frame.
- Enter o un doppio clic su un frame apre il suo codice alla sua riga, anche dopo che il
  programma è andato avanti: il dump è un'istantanea.
- **Copia** (`debug.copyDump`) mette il dump negli appunti come testo, impaginato
  come lo stampa `jstack`; **Apri come testo** (`debug.openDumpAsText`) lo apre
  in una scheda in sola lettura; **Rifai** ne prende uno nuovo.

Un thread che era in esecuzione quando è stato preso il dump non ha stack delle chiamate, e la
finestra lo dice e suggerisce Pausa, poi Rifai. Succede con Java quando
un breakpoint ferma solo il proprio thread (vedi
[I thread in un programma Java](/docs/java#threads-in-a-java-program)). Il dump dei thread funziona
con Java, Python, Go e ogni altro debugger che elenca i thread; le
goroutine di Go sono elencate come thread.

## Stack paralleli

**Debug: Stack paralleli** (`debug.parallelStacks`, accanto a Dump dei thread in
**Esegui ▸ Debugger** e nei menu della vista Thread e dello stack delle chiamate) disegna lo
stack delle chiamate di ogni thread come un unico albero, come fa la finestra Parallel Stacks di Visual Studio.
Le chiamate più esterne sono in basso. I thread passati per le stesse
chiamate condividono un riquadro, che indica quanti thread contiene, e l'albero si ramifica
dove hanno preso strade diverse, così venti worker in attesa nello stesso punto sono un solo
riquadro di venti thread. Un frame i cui thread sono su righe diverse della stessa
funzione dice *più righe*.

Il thread a schermo è evidenziato fino in cima, attraverso ogni riquadro che attraversa
e il suo frame più in alto. Un clic su un frame, o Enter su di esso, apre la sua riga.
**Copia** (anche qui `debug.copyDump`) mette l'albero negli appunti come testo
rientrato, e **Rifai** lo disegna di nuovo. Come per il dump dei thread, un programma in esecuzione viene messo in pausa per un istante
e poi prosegue, e i thread che erano in esecuzione a una sosta, senza stack da disegnare,
vengono contati in una nota. Verificato con Python, Java e Go.

## Disassemblato e memoria

Per C, C++, Rust e Go, la terza area della finestra Debug mostra il codice macchina
e la memoria del programma oltre alla sua console, come fanno VS Code, Visual
Studio e IntelliJ. Tre interruttori nell'intestazione dell'area passano tra
**Console** (`debug.showConsoleArea`), **Disassemblato** e **Memoria**. **Debug: Mostra il disassemblato**
(`debug.showDisassembly`) e **Debug: Mostra la memoria** (`debug.showMemory`), anche
in **Esegui ▸ Debugger**, aprono la finestra Debug su di esse. Entrambe le viste richiedono un
debugger che le offra: CodeLLDB, che fa il debug di Rust, C e C++, GDB, che
fa il debug di C e C++, e Delve, che fa il debug di Go, le offrono. Con un altro debugger, la vista dice che non può.

**Disassemblato** mostra le istruzioni macchina intorno al frame selezionato,
circa 120, con i loro indirizzi. L'istruzione a cui si trova il frame è
segnata e selezionata, e ogni gruppo di istruzioni è etichettato con la riga del sorgente
da cui proviene. Fai doppio clic su un'istruzione per aprire la sua riga del sorgente.
L'elenco viene riempito di nuovo a ogni sosta e quando scegli un altro frame nello stack delle
chiamate.

![shelf.go in pausa alla riga 39 in un programma Go, con la vista Disassemblato della finestra Debug aperta accanto a Variabili: istruzioni macchina come CALL main.discountFor(SB) e MOVSD_XMM X0, 0x58(SP) con i loro indirizzi, gruppi etichettati shelf.go:37, shelf.go:38 e shelf.go:39, e l'istruzione a cui si trova il frame evidenziata](/screenshots/docs/debug-disassembly.png "La vista Disassemblato: le istruzioni intorno alla riga fermata, ogni gruppo etichettato con la sua riga del sorgente.")

Mentre l'elenco del Disassemblato ha la tastiera, **Scavalca** ed **Entra**
avanzano di un'istruzione alla volta invece che di una riga, come nella vista Disassembly di VS Code.
**Debug: Esegui istruzione**
(`debug.stepOverInstruction`) e **Debug: Entra nell’istruzione**
(`debug.stepIntoInstruction`), in **Esegui ▸ Passo passo**, lo fanno da qualsiasi punto; Entra
nell’istruzione segue una chiamata dentro la funzione chiamata. Con un debugger che
avanza solo per riga, lo dicono nella barra di stato.

**Memoria** mostra la memoria del programma come righe di 16 byte: l'indirizzo, i
byte in esadecimale e gli stessi byte come testo. Legge 256 byte alla volta;
i pulsanti ◀ e ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) mostrano
i 256 byte prima o dopo. Digita un indirizzo
(`0x…`) o un'espressione, come il nome di una variabile, nel suo campo e premi
Enter: un'espressione mostra la memoria dove si trova il suo valore. **Mostra la memoria**
(`debug.viewSelectedMemory`), nel menu contestuale di una variabile in Variabili,
apre la vista su quella variabile.
La memoria che non si può leggere, o un'espressione senza indirizzo, viene segnalata nella
vista.

Per cambiare la memoria mentre il programma è in pausa, fai doppio clic su una riga della
vista Memoria, premi F2, o scegli **Modifica byte…** nel suo menu contestuale, e
digita i nuovi byte, in esadecimale o come "testo tra virgolette". Vengono scritti solo i byte che hai
cambiato, e la vista Memoria e Variabili mostrano i nuovi valori.
Funziona con CodeLLDB, GDB e Delve.

Quando il debugger dice che la memoria è cambiata, per esempio dopo che hai impostato il valore di una
variabile, la vista Memoria rilegge la sua pagina se la modifica vi ricade.

### Breakpoint sui dati a un indirizzo

**Debug: Aggiungi breakpoint sui dati a un indirizzo…** (`debug.addDataBreakpointAtAddress`),
anche nel menu contestuale di una riga della vista Memoria, ferma il programma quando vengono scritti byte a
un indirizzo, come New Data Breakpoint di Visual Studio. Chiede
l'indirizzo (dal primo byte della riga selezionata, o digitato come `0x…`) e quanti
byte sorvegliare, 4 all'inizio. L'elenco Breakpoint li mostra uno per uno: Enter apre la
vista Memoria su di esso, e Alt+D lo rimuove. Un indirizzo appartiene a una sola esecuzione del
programma, e cambia da un'esecuzione all'altra, quindi questi durano per la sessione di debug e non
vengono salvati. Richiedono un debugger che sorvegli la memoria per indirizzo (il
`supportsDataBreakpointBytes` di DAP), come CodeLLDB; l'adattatore di debug di GDB non
offre breakpoint sui dati, quindi lì il comando lo dice.

### Breakpoint di istruzione

Nella vista Disassemblato, fai clic sul margine prima dell'indirizzo di un'istruzione,
premi F9, o usa il menu contestuale della riga per mettere un breakpoint su quella sola
istruzione macchina. Il programma si ferma lì, e la vista Disassemblato si apre
su di essa. **Modifica breakpoint…** sulla riga gli dà una condizione e un numero di passaggi,
come un breakpoint di riga. L'elenco Breakpoint mostra anche i breakpoint di
istruzione della sessione: Enter apre la vista Disassemblato su uno di essi, e
Alt+D lo rimuove. Un indirizzo appartiene a una sola esecuzione del programma, quindi i breakpoint di
istruzione durano per la sessione di debug. Funzionano con CodeLLDB, GDB e Delve.

## Sorgenti e moduli caricati

Mentre una sessione è in corso, due elenchi mostrano cosa ha caricato il programma. Entrambi sono in
**Esegui ▸ Debugger** e nella palette, dove sono in grigio quando nessuna sessione
è in corso.

**Debug: Sorgenti caricati…** (`debug.loadedSources`), come Loaded
Scripts di VS Code, elenca gli script e i file sorgente che il programma ha caricato: prima i file
del tuo progetto, poi gli altri file, poi il codice che il debugger ha solo in
memoria, come i moduli di Node.js stesso (`<node_internals>/…`) e il codice eseguito
tramite `eval`. Digita per filtrare. Enter su un file lo apre nella sua scheda, dove
i breakpoint funzionano come ovunque. Enter sul codice in memoria lo apre in sola lettura, con
il testo fornito dal debugger, come descrive [Codice senza un file](#code-without-a-file).

![L'elenco Debug: Sorgenti caricati… sopra una sessione JavaScript in pausa: prima shelf.js segnato cartella del progetto, poi \<node_internals\>/_http_agent, _http_client, async_hooks, buffer e altri, ciascuno segnato sola lettura, dal debugger · Saltato da skipFiles](/screenshots/docs/debug-loaded-sources.png "Sorgenti caricati in una sessione Node.js: prima il file del progetto, poi i moduli di Node.js stesso.")

**Debug: Moduli…** (`debug.modules`), come la finestra Modules di Visual Studio,
elenca le librerie, gli assembly o i moduli che il programma ha caricato, prima il tuo
codice. Ogni riga mostra ciò che il debugger ne dice: se i suoi simboli sono
caricati, la sua versione, se è il tuo codice o è ottimizzato, il suo intervallo di indirizzi,
e il suo percorso. Enter o Alt+C copia il percorso del modulo.

![L'elenco Debug: Moduli… sopra una sessione C# in pausa in Checkout.cs: prima Shelf.dll con Symbols loaded. e il suo percorso nella cartella bin/Debug/net10.0 del progetto, poi System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll e System.Runtime.InteropServices.dll, ciascuno con Symbols not found. e il suo percorso nel runtime condiviso di .NET](/screenshots/docs/debug-modules.png "Moduli in una sessione C#: prima l'assembly del programma stesso, con i suoi simboli caricati, poi gli assembly .NET che usa.")

Quale elenco riempie un debugger:

| Debugger | Sorgenti caricati | Moduli |
| --- | --- | --- |
| JavaScript e TypeScript (vscode-js-debug) | sì | no |
| Rust, C e C++ (CodeLLDB) | no | sì, con lo stato dei simboli |
| C# (netcoredbg) | no | sì |
| Python (debugpy) | no | i moduli il cui codice è stato eseguito sotto il debugger, come il tuo script come `__main__`; non ogni import |
| Java, Go | no | no |

Quando il debugger non riempie un elenco, come quelli di Java e Go che non ne riempiono nessuno, il
comando lo dice nella barra di stato. Gli elenchi seguono il programma mentre
gira: un sorgente o un modulo che scarica esce dall'elenco.

## Codice senza un file

Quando un programma JavaScript o TypeScript si ferma in, o entra in, codice che il
debugger tiene solo in memoria, come il codice eseguito tramite `eval`, quel codice si apre in una scheda in sola lettura, chiamata come la chiama il debugger
(come `<eval>/VM46947589`), con la riga corrente segnata, come lo mostra VS Code.
La scheda si apre una volta per
sessione; una sosta successiva nello stesso codice la porta in primo piano. Lo stack delle chiamate
mostra questi frame come tutti gli altri, e un clic su uno apre il suo codice.

![Una scheda in sola lettura chiamata \<eval\>/VM46947589 che contiene le cinque righe di una funzione report, con la riga 3 debugger; segnata come riga corrente, e la finestra Debug con lo stack delle chiamate global.report:3, VM46947589 sopra \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Codice eseguito tramite eval, mostrato in sola lettura dove si è fermato.")

In quella scheda si possono impostare breakpoint. Durano solo per quella sessione di debug:
non vengono salvati, e spariscono quando la sessione termina, perché il codice esiste
solo in quell'esecuzione del programma.

Una pausa mentre il programma aspetta dentro il codice di Node.js stesso, in un timer per
esempio, mostra comunque la tua riga, non gli interni di Node.js. Il debugger di Python
lascia fuori dallo stack delle chiamate il codice eseguito tramite `exec` per impostazione predefinita, quindi in pratica
questo vale per JavaScript e TypeScript. Una sosta precedente in quel codice, vista nella
[Cronologia di debug](#debug-history), dice ancora che non c'è sorgente.
