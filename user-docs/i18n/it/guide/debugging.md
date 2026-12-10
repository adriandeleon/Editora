---
title: Debug
description: "Avvia il debug tramite il Debug Adapter Protocol: la finestra Debug, i suoi tasti e la sua console, e ogni comando e menu del debugger."
source: 74f8dddb1091
---

Editora fa il debug di [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript e TypeScript**](/docs/javascript-typescript#debugging) (Node.js e browser),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C e C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart e Flutter**](/docs/dart#debugging) e [**Lua**](/docs/lua#debugging) tramite il Debug Adapter Protocol, con una finestra strumenti Debug in stile IntelliJ (`M-g d` in Emacs,
Ctrl+Shift+Y in CUA e Sublime Text, Ctrl+Shift+D in VS Code, Alt+5 in
IntelliJ IDEA; su macOS ⌘ al posto di Ctrl, e ⌘5 in IntelliJ IDEA). Il debug
è **attivo per impostazione predefinita**, e il debugger di ogni linguaggio parte non appena il suo adattatore
viene trovato ([Installare gli adattatori](/docs/debugging-adapters#installing-adapters)); l'interruttore è **Abilita
il debug (DAP)** in **Impostazioni → Debug**. Le configurazioni del file
`.vscode/launch.json` di un progetto partono come le fa partire VS Code
([Configurazioni di launch.json](/docs/debugging-sessions#launchjson-configurations)), e si può aggiungere qualsiasi altro
debugger che parli il protocollo
([Adattatori di debug tuoi](/docs/debugging-adapters#debug-adapters-of-your-own)). Puoi fare il debug di più programmi
contemporaneamente, ciascuno in una sessione propria
([Più sessioni](/docs/debugging-sessions#several-sessions)), e un [composto](/docs/debugging-sessions#compounds) ne avvia
diversi insieme. Gli script di shell diverse da Bash, come zsh o fish,
non si possono sottoporre a debug; [Esegui con traccia](/docs/run-debug#run-with-trace) mostra ogni riga di uno
script mentre viene eseguita.

Questa pagina avvia una sessione e tratta la finestra Debug e ogni comando del
debugger; sessioni, breakpoint, valori, thread e adattatori hanno ciascuno una pagina
propria ([Altro sul debug](#more-on-debugging)). La configurazione specifica di ogni linguaggio,
il debug dei test e le particolarità si trovano nella sua pagina sotto **Linguaggi** nella barra laterale.

## Avviare il debug

1. **Imposta un breakpoint** sulla riga in cui il programma deve fermarsi: fai clic sulla
   striscia a sinistra dei numeri di riga, oppure usa **Debug: Attiva/disattiva breakpoint**
   (`debug.toggleBreakpoint`) sulla riga del cursore. Il suo tasto è F9 nelle mappature dei tasti
   VS Code, CUA e Sublime Text, Ctrl+F8 (⌘F8 su macOS) nella mappatura dei tasti IntelliJ
   IDEA, e `C-c C-b` in Emacs. Un punto segna la riga.
2. **Avvia il programma** nel debugger con **Debug: Avvia / Continua**
   (`debug.start`): F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9
   (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA, e `C-c C-d d` in Emacs. Fa
   il debug del file corrente, come fa **Debug del file** nel menu contestuale
   dell'editor. In un progetto Maven o Gradle, **Debug: Esegui il debug della classe principale…**
   (`debug.mainClass`) sceglie invece una classe principale.
3. Quando il programma raggiunge il breakpoint, si ferma lì: la riga viene segnata,
   e la [finestra Debug](#the-debug-window) si apre con lo stack delle chiamate, le
   variabili e la console. Avanza nel codice con Scavalca, Entra
   ed Esci, prosegui fino al breakpoint successivo con Avvia / Continua, e termina
   la sessione con Interrompi. I tasti sono in
   [Comandi e menu](#commands-and-menus).

Che cosa esegue Avvia / Continua per un file, come un test, il server di un'app web o uno
script, è descritto nella pagina di ogni linguaggio sotto **Linguaggi**. Per avviare una sessione
in un altro modo, da una configurazione di launch.json, da una configurazione di esecuzione salvata o da un
programma già in esecuzione, vedi [Avviare una sessione](/docs/debugging-sessions).

Quando un file non può essere sottoposto a debug, la barra di stato dice perché e che cosa fare: il debug
Python o JavaScript è disattivato, debugpy non è stato trovato per l'interprete
Python, oppure vscode-js-debug o Node.js non sono stati trovati.

## La finestra Debug

![Un programma Java in pausa a un breakpoint in Shelf.java con sotto la finestra strumenti Debug: lo stack delle chiamate, un albero delle variabili con l'elenco items espanso, e la console](/screenshots/features/debugging.png "In pausa a un breakpoint: stack delle chiamate, variabili e console nella finestra Debug.")

La finestra Debug ha una vista dei thread e dello stack delle chiamate, un albero delle variabili caricato su richiesta con
**imposta valore**, **espressioni di controllo**, un [campo di valutazione](/docs/debugging-values#evaluating-expressions) e una
console. Durante la sospensione, i **valori
inline** compaiono dopo ogni riga e passare il mouse su una variabile ne mostra il valore.
Passare il mouse su un attributo mostra l'intera espressione: la `x` di `p.x` mostra
`p.x`, non una variabile chiamata `x`. L'hover si ferma a una chiamata o a un indice, quindi
non esegue mai codice.

In Variabili e nelle espressioni di controllo, il nome, il valore e il tipo di ogni riga sono colorati come
il codice nel tema corrente dell'editor: stringhe, numeri, costanti come `true`,
`null` e `None`, e nomi di tipo, compreso ogni elemento di un valore list o
dict. Un'espressione di controllo che non si può valutare mostra invece il messaggio del debugger in corsivo
rosso.

Quando la finestra strumenti è abbastanza larga, stack delle chiamate, variabili e console stanno affiancati;
si impilano quando è stretta. Uno stack delle chiamate profondo elenca prima i suoi primi 50
frame, e altri quando li chiedi ([Lo stack delle chiamate](/docs/debugging-values#the-call-stack)). La
console manda a capo le righe lunghe.
Viene svuotata a ogni avvio e conservata dopo la fine della sessione, e il suo
menu contestuale ha **Pulisci console**. Il tasto Trova della tua mappatura dei tasti nella console,
oppure **Debug: Cerca nella console** (`debug.findInConsole`) da qualsiasi punto, apre
sopra di essa una barra di ricerca che cerca mentre digiti: Invio va alla corrispondenza successiva,
Shift+Invio alla precedente, ed eseguire di nuovo il comando va anch'esso alla
corrispondenza successiva. Conserva gli ultimi 200.000 caratteri;
quando l'output più vecchio è stato scartato, la riga di stato della finestra Debug lo dice.

Un indicatore di attività accanto allo stato della finestra Debug gira mentre sono in corso la build prima dell'avvio,
l'avvio della sessione o il programma, e si ferma mentre il programma è
in pausa (a un breakpoint, un passo o Pausa). Pausa funziona solo su un programma
in esecuzione, quindi è disattivata mentre il programma è in pausa, in avvio o in fase di
build. In Java, Pausa ferma ogni thread del programma, e Continua li riprende
tutti (vedi [I thread in un programma Java](/docs/java#threads-in-a-java-program)).
**Riavvia** è disattivato per un debugger collegato a un test o a una build (il suo
tooltip spiega perché); una sessione avviata con *Debug → Collega* può comunque essere
riavviata.

### Con quale runtime gira una sessione

Accanto a quello stato, la finestra Debug indica il runtime con cui gira il programma
in debug, come [fa la finestra Esegui](/docs/run-debug#which-runtime-a-program-runs-under): il
JDK di un avvio Java, il Python con cui debugpy esegue lo script, oppure il
Node.js di un avvio JavaScript. Il nome scompare quando la sessione termina. Una
sessione avviata con *Debug → Collega* non ne mostra nessuno, perché il programma era
già in esecuzione.

### Tasti nella finestra Debug

Avviare una sessione o fermarsi a un breakpoint non sposta mai il focus della tastiera
nella finestra Debug: il focus resta nell'editor, con il cursore sulla
riga di fermata. Una fermata riapre la finestra Debug se l'avevi chiusa.

Quando fai clic nella finestra Debug, singoli tasti guidano la sessione, come in
gdb:

| Tasto | Azione |
| --- | --- |
| `c` | Avvia o continua |
| `p` | Pausa |
| `n` | Scavalca |
| `s` | Entra |
| `f` | Esci (finish) |
| `u` | Esegui fino al cursore |
| `b` | [Passo indietro](/docs/debugging-values#stepping-backward) |
| Shift+C | [Continua all'indietro](/docs/debugging-values#stepping-backward) |
| Shift+K | Interrompi |
| Shift+R | Riavvia |

Interrompi e Riavvia richiedono Shift, così una `k` o una `r` digitata per sbaglio in un elenco non fa nulla
al programma. I tasti non valgono mentre scrivi nel campo di valutazione o nel
campo di input della console.
L'esecuzione passo passo mantiene il focus nella finestra Debug, così puoi fare un passo dopo l'altro.
Il tooltip di un pulsante della barra degli strumenti mostra sia il suo tasto nella tua mappatura dei tasti sia il suo tasto nella
finestra Debug, per esempio «Scavalca (F10 · in questa finestra: N)».

### Input del programma nella console di debug

Un programma **Java**, **Python**, **JavaScript** o **Rust** in debug può leggere il suo
standard input dalla console di debug, quindi un programma Python che chiama `input()` attende
una riga digitata lì.
Il campo fa una di due cose, e il suo prompt dice quale:

- Mentre il programma **è in esecuzione**, Invio invia la riga al programma (anche una riga
  vuota conta).
- Mentre è **in pausa**, Invio valuta un'espressione.

Il campo accetta i tasti di modifica della tua mappatura dei tasti, come fanno i
[campi di valutazione](/docs/debugging-values#typing-an-expression).

Termina l'input con `Ctrl+D` nel campo, con il menu contestuale della console, oppure con
*Debug: Termina l’input del programma (EOF)* (`debug.endProgramInput`).

In questa modalità Editora avvia il programma da sé invece di lasciarlo fare
al debugger, e lo ferma con Interrompi, Riavvia, un nuovo avvio, un avvio non riuscito o
la chiusura della finestra. La sessione termina quando il programma esce, dopo il suo ultimo
output, e la console riporta il codice di uscita. L'output di un programma Python non è
bufferizzato, quindi un prompt compare prima che il programma si metta in attesa. Le righe scritte su stdout
e stderr quasi nello stesso momento possono comparire in qualsiasi ordine.

È **attivo per impostazione predefinita**. L'interruttore, **Esegui il programma in debug nella console
di debug (input del programma)**, si trova nella scheda **Programmi in debug** di
**Impostazioni → Debug** (oppure usa
*Debug: Attiva/disattiva l’input del programma nella console di debug*,
`debug.toggleProgramConsole`) e ha effetto dall'avvio successivo. Si applica
a un programma Java o Rust avviato, e a un programma Python o JavaScript
avviato su questo computer; un file Python o JavaScript su un host remoto, in WSL o in un
container non ne è interessato, e nemmeno le sessioni collegate.

**Esegui il programma in una scheda Terminale**, subito sotto, esegue quel programma
in una scheda della finestra strumenti [Terminale](/docs/terminal#run-and-debug-programs-in-a-terminal)
invece che nella console di debug. Usalo per un programma che disegna sullo
schermo, legge singoli tasti o chiede una password. Il suo output e il suo input sono
allora in quella scheda, intitolata *Debug: \<file\>*, che resta quando il programma
termina. La prima riga della console di debug indica la scheda. L'uscita del programma
termina comunque la sessione, e Interrompi termina il programma. È disattivato per impostazione predefinita e richiede
che l'interruttore della console del programma sia attivo.

Con l'interruttore disattivato, è il debugger ad avviare da sé un programma Java. Un programma che
stampa molto riceve allora il suo output nella console ben dopo averlo scritto; la
sessione termina, e la riga di uscita compare, solo quando ne è arrivata l'ultima parte.
Fino ad allora lo stato della finestra Debug indica *Programma terminato, l’output sta ancora arrivando*. La
console riporta comunque il codice di uscita del programma su Linux e macOS quando il
programma gira su questa macchina. Su Windows, e su un host remoto, in WSL o in un container,
dice invece «Il programma è terminato.». L'output di un programma JavaScript, compreso
`process.stdout.write`, raggiunge comunque la console, ma il programma non può leggere
input.

### Valori e gruppi nella console di debug

Un oggetto nella console di debug si può aprire sul posto, come nell'albero
Variabili. Una riga che inizia con ▸ ha dei campi: fai clic su di essa, oppure porta il cursore
lì e premi Invio, per mostrarli rientrati sotto di essa. Un campo con campi propri
si apre allo stesso modo, e un secondo clic chiude il valore. Questo funziona per:

- Un'espressione che valuti nella console mentre il programma è in pausa, con
  qualsiasi debugger. Se il debugger non ha più il valore dopo che il programma
  è andato avanti (java-debug li dimentica), aprirlo lo dice.
- Un oggetto che un programma JavaScript registra (`console.log("user", user)`), quando il
  debugger JavaScript riporta la chiamata stessa: in un browser, e quando ti
  colleghi a Node.js.

Quando il debugger JavaScript riporta un `console.log`, mostra anche:

- **Gruppi.** Le righe di `console.group()` sono rientrate sotto la sua etichetta,
  su cui puoi fare clic per comprimerlo ed espanderlo una volta che il gruppo è terminato.
  Un gruppo `console.groupCollapsed()` si comprime da solo quando termina.
- **Origine.** Il file e la riga che hanno stampato la riga, dopo il suo testo
  (`app.js:12`). Fai clic per aprire quella riga.

Un programma Node.js che Editora avvia mostra il proprio output come testo, quindi
anche gli oggetti registrati compaiono lì come testo semplice. Per aprirli sul posto, avvia il
programma con `--inspect` e usa [Collega a un processo](/docs/debugging-sessions#attach-to-process).
Le espressioni che valuti mentre il programma è in pausa si aprono sul posto in entrambi i casi.

## Comandi e menu

Ogni azione del debugger è un comando, quindi si trova nella palette e le si può assegnare un
tasto in Impostazioni → Mappature tasti.

Quando un file non può essere sottoposto a debug perché il suo debugger non è installato, ed
Editora può installarlo, il file mostra un banner con un pulsante **Installa**.
**Debug: Mostra il log dell’adattatore di debug** (`debug.showAdapterLog`) apre ciò che il
debugger dell'ultima sessione ha scritto sul suo output di errore; quando una sessione termina
perché il suo debugger è uscito, il messaggio indica il debugger e aggiunge le sue ultime
righe.

Il menu **Esegui** disattiva ciò che la finestra non può usare, e dice perché quando punti
la riga:

- Una riga valida solo per alcuni linguaggi li indica: **Esegui il debug della classe principale (Java)…**,
  **Collega a Delve remoto (Go)…**, **Ascolta Xdebug (PHP)**, **Esegui il debug
  nel browser (JavaScript)…**, **Attiva/disattiva breakpoint di metodo (Java)**. È disattivata
  mentre in primo piano c'è un file di un altro linguaggio, o una sessione di un altro debugger.
  Senza un file sottoponibile a debug e senza sessione, le righe di avvio restano attive.
- Le righe dei breakpoint sono disattivate in un file in cui il debugger non può fermarsi.
- Mentre una sessione è in corso, le righe che il suo debugger non offre sono disattivate: Entra in modo
  mirato, i passi per istruzione, Riavvia il frame, Disassemblato, Memoria, Sorgenti
  caricati, Moduli e i logpoint, a seconda del debugger.

| Azione | Comando | Tasto Emacs | Altre mappature dei tasti |
| --- | --- | --- | --- |
| Avvia / continua | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Continua | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pausa | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Interrompi | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Interrompi ogni sessione ([Più sessioni](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (palette) | — |
| Riavvia | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Scavalca | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Entra | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 in pausa (altrimenti schermo intero); IntelliJ: F7 |
| Esci | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Scavalca / entra in una singola istruzione macchina ([Disassemblato](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (palette) | — |
| Esegui fino al cursore | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Esegui fino al cursore oltrepassando ogni breakpoint | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Salta alla riga | `debug.jumpToLine` | `C-c C-d j` | — |
| Far scavalcare a Entra il codice di un frame ([Non entrare](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (palette) | — |
| [Passo indietro o continua all'indietro](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (palette) | — |
| Far registrare il programma a GDB ([Registra l'esecuzione](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (palette) | — |
| Attiva/disattiva breakpoint | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Attiva/disattiva breakpoint temporaneo | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| Attiva/disattiva [breakpoint di registrazione](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (palette) | — |
| Attiva/disattiva breakpoint di metodo (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Attiva/disattiva watchpoint di campo (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Attiva/disattiva [breakpoint nella lambda](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| Attiva/disattiva [breakpoint in linea](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (palette) | — |
| Modifica breakpoint | `debug.editBreakpoint` | `C-c C-d e` | — |
| Aggiungi un [logpoint](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Aggiungi un [breakpoint attivato](/docs/debugging-breakpoints#triggered-breakpoints) che ne attende un altro | `debug.addTriggeredBreakpoint` | (palette) | — |
| Mettere il breakpoint della riga del cursore in un [gruppo](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (palette) | — |
| Attivare o disattivare i breakpoint di un gruppo | `debug.toggleBreakpointGroup` | (palette) | — |
| [Esportare o importare i breakpoint](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (palette) | — |
| Scegliere i breakpoint sulle eccezioni | `debug.toggleExceptionBreakpoints` | (palette) | — |
| Dare a un filtro di eccezioni una [condizione che il debugger verifica](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (palette) | — |
| Fermarsi su un'eccezione [di un tipo che indichi](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (palette) | — |
| Mostrare di nuovo la [scheda dell'eccezione](/docs/debugging-breakpoints#exception-card) | `debug.showException` | (palette) | — |
| Fare il debug del solo file corrente, come fa **Debug del file** | `debug.debugFile` | (palette) | — |
| Fare il debug di una classe principale del progetto | `debug.mainClass` | (palette) | — |
| Fare il debug della classe principale su cui si trova il cursore | `debug.mainClassAtCaret` | (palette) | — |
| Fare il debug di una configurazione di esecuzione salvata | `debug.config` | (palette) | — |
| Avviare una [configurazione di launch.json](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (palette) | — |
| Avviare un [composto](/docs/debugging-sessions#compounds) | `debug.startCompound` | (palette) | — |
| Creare o modificare i composti del progetto | `debug.editCompounds` | (palette) | — |
| Aprire [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (palette) | — |
| Debug tramite strumento di build | `debug.viaBuild` | (palette) | — |
| Collegarsi a una JVM o a un Node.js in esecuzione | `debug.attach` | `C-c C-d a` | — |
| Collegarsi a un programma su questa macchina ([Collega a un processo](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (palette) | — |
| Collegarsi a un programma sotto gdbserver altrove ([Collega a un programma remoto](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (palette) | — |
| Collegarsi a un programma Go sotto un Delve headless ([Collega a Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (palette) | — |
| Ricollegarsi all'ultimo indirizzo | `debug.reattach` | `C-c C-d S-a` | — |
| Aprire un [core dump](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (palette) | — |
| [Ascolta Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (palette) | — |
| Aprire la [finestra Valuta](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Andare al [campo di valutazione](/docs/debugging-values#the-evaluate-field-in-variables) in Variabili | `debug.focusEvaluate` | (palette) | — |
| Fissare un valore alla riga del cursore ([valori fissati](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (palette) | — |
| Rimuovere i valori fissati sulla riga del cursore | `debug.unpinLine` | (palette) | — |
| Mostrare i numeri in esadecimale | `debug.toggleHex` | (palette) | — |
| Mostrare un numero in un'altra base ([Mostra valore come](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (palette) | — |
| Mostrare i valori senza i tuoi [renderer dei tipi](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (palette) | — |
| Mostrare ogni thread ([vista Thread](/docs/debugging-threads#threads-view)) | `debug.threads` | (palette) | — |
| Nascondere o elencare le goroutine del runtime Go, o filtrarle ([Goroutine](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (palette) | — |
| Fare un [dump dei thread](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (palette) | — |
| Disegnare lo stack di ogni thread come un unico albero ([Stack paralleli](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (palette) | — |
| Tornare indietro o andare avanti tra le fermate precedenti ([Cronologia di debug](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (palette) | — |
| Elencare le fermate della sessione | `debug.showHistory` | (palette) | — |
| Mostrare la [vista Disassemblato o Memoria](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (palette) | — |
| Elencare i [sorgenti o moduli caricati](/docs/debugging-threads#loaded-sources-and-modules) del programma | `debug.loadedSources`, `debug.modules` | (palette) | — |
| Attivare o disattivare il debugger di qualsiasi linguaggio, tranne quelli di Java e di Firefox | `debug.toggleAdapter` | (palette) | — |
| Impostare il percorso di un adattatore | `debug.setAdapterPath` | (palette) | — |
| Cambiare un'impostazione di **Impostazioni → Debug** | `debug.changeSetting` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura dei tasti Emacs predefinita; **Altre mappature dei tasti** riporta
le combinazioni assegnate dalle mappature dei tasti CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna le assegna). Su macOS usano perlopiù ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura dei tasti, e
[Tasti del debugger](/docs/keymaps#debugger-keys) le confronta.

I comandi di esecuzione passo passo sono anche
pulsanti nella finestra Debug, e la maggior parte delle azioni del debugger si trova nel menu **Esegui**.
Il suo livello principale ha Avvia / Continua, Esegui il debug della classe principale, Collega, Interrompi, Interrompi tutte
e Riavvia. Il resto è in quattro sottomenu:

- **Avvia e collega**: esegui ed esegui il debug della configurazione selezionata (`run.selectedConfig`, `debug.selectedConfig`), Avvia
  configurazione, Avvia composto, Modifica composti, Collega a un processo, Collega a un
  programma remoto, Collega a Delve remoto, Ricollega, Apri core dump, Ascolta
  Xdebug, Esegui il debug nel browser e Collega al browser.
- **Passo passo**: Pausa, avanzamento per riga o per istruzione, Entra in modo mirato
  ([Java](/docs/java#stepping-through-java-code)), Esegui fino al cursore, Forza esecuzione fino al
  cursore, Riavvia il frame, Non entrare qui, e Registra l'esecuzione, Passo indietro
  e Continua all'indietro.
- **Breakpoint**: Attiva/disattiva breakpoint e gli altri tipi di breakpoint (con
  logpoint e breakpoint attivati), Modifica breakpoint, l'elenco dei breakpoint,
  i gruppi, l'esportazione e l'importazione, Silenzia breakpoint, i breakpoint sulle eccezioni e
  Aggiungi breakpoint di eccezione.
- **Debugger**: Applica le modifiche al codice, la valutazione, le espressioni di controllo, i valori fissati,
  i valori esadecimali, Disattiva i renderer dei tipi, Mostra eccezione, Cronologia di debug, la
  vista Thread, Dump dei thread, Stack paralleli, le viste Sorgenti caricati, Moduli,
  Disassemblato e Memoria, e Modifica gli adattatori di debug.

## Altro sul debug

Il resto del debugger ha pagine proprie:

- [Sessioni di debug e collegamento](/docs/debugging-sessions): più sessioni contemporaneamente, configurazioni di launch.json, composti, collegamento a un programma in esecuzione o remoto, e apertura di un core dump.
- [Breakpoint](/docs/debugging-breakpoints): breakpoint di riga, condizionali, logpoint, temporanei, attivati, nelle lambda, in linea, di metodo, di campo e sulle eccezioni, e come gestirli, raggrupparli e condividerli.
- [Passo passo e ispezione dei valori](/docs/debugging-values): esecuzione passo passo, esecuzione fino al cursore e passi all'indietro; l'albero Variabili, le espressioni di controllo, la valutazione delle espressioni e i modi di visualizzare un valore.
- [Thread, cronologia e memoria](/docs/debugging-threads): Cronologia di debug, la vista Thread, i dump dei thread, Stack paralleli, disassemblato e memoria, sorgenti caricati e codice senza file.
- [Adattatori di debug e debug remoto](/docs/debugging-adapters): installare l'adattatore di debug di ogni linguaggio, aggiungere un debugger tuo, e fare il debug su un host remoto, in un container o in WSL.

## Pagine correlate

Per inviare richieste HTTP da file `.http`, vedi il
[Client HTTP](/docs/http-client). Per i task di Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen e Babashka, vedi
[Strumenti di build](/docs/build-tools). La prima build in una cartella, con o senza
wrapper, ti chiede prima di [rendere attendibile la cartella](/docs/trusted-folders),
perché la build esegue codice fornito dal repository; solo per le build Go non viene
chiesto, dato che `go build` non esegue mai il codice di un modulo.
