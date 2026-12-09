---
title: Breakpoint
description: "Breakpoint di riga, condizionali, logpoint, temporanei, attivati, nelle lambda, in linea, di metodo, di campo e sulle eccezioni, e come gestirli, raggrupparli e condividerli."
source: c3e0b7b9a38c
---

Fa parte di [Debug](/docs/debugging), che avvia una sessione, descrive la finestra Debug ed elenca ogni comando del debugger.

I breakpoint stanno in una striscia del margine all'estrema sinistra e vengono salvati per progetto. Fai clic
sulla striscia per impostarne o rimuoverne uno; ciascun tipo descritto sotto ha il proprio comando e il proprio simbolo.

## Modifica breakpoint

**Modifica breakpoint** (`debug.editBreakpoint`, `C-c C-d e` nella mappa dei tasti Emacs,
anche nel menu contestuale di un breakpoint) è un modulo con una **condizione**, un **numero di passaggi**, un **messaggio
di log** (che lo trasforma in un [logpoint](#logpoints) che registra e non si sospende mai), un
interruttore **Attivo**, **Rimuovi dopo il primo arresto**, che lo rende un
[breakpoint temporaneo](#temporary-breakpoints), **Registra e continua**,
che lo rende un [breakpoint di registrazione](#recording-breakpoints), **Attendi**,
che lo rende un [breakpoint attivato](#triggered-breakpoints),
**Gruppo**, che lo mette in un [gruppo](#breakpoint-groups), e tre
[filtri](#breakpoint-filters) che lo limitano ad alcuni thread, chiamanti o a un solo
oggetto. Il suo titolo indica il file e la riga, come *Modifica
breakpoint — Main.java:27*, e il codice della riga viene mostrato sopra i campi, perché
il modulo può coprire quella riga. Il numero di passaggi lo fa fermare solo a quel passaggio: `5`
si ferma al quinto. Python accetta anche forme come `>= 3` o `% 2`; gli altri
debugger accettano solo un numero, e il suggerimento del campo dice quale. Un breakpoint
con una condizione o un numero di passaggi viene disegnato come condizionale. Vengono rispettati anche
i breakpoint nei file chiusi.

![Il modulo Modifica breakpoint per la riga 50 di Shelf.java sopra l'editor: il codice della riga sopra i campi, un campo Condizione con item.price() > 1.0 digitato, un Messaggio di log vuoto, un campo Numero di passaggi il cui suggerimento dice Ogni passaggio, o un numero: 5 si ferma al quinto, Attivo spuntato, Rimuovi dopo il primo arresto, e i pulsanti Annulla e OK](/screenshots/docs/edit-breakpoint.png "Modifica breakpoint: una condizione, un numero di passaggi, o un messaggio di log che lo trasforma in un logpoint.")

## Breakpoint spostati e non verificati

Il debugger può impostare un breakpoint su una riga diversa da quella che hai scelto: in
Python, un breakpoint su una riga vuota o di commento va su una riga vicina con del codice.
Il breakpoint si sposta allora su quella riga, e la barra di stato lo dice. Se quella riga
ha già un breakpoint, quello spostato viene rimosso e viene mantenuto quello già presente,
con la sua condizione.

Mentre una sessione è in corso, un breakpoint che il debugger **non ha verificato** (il suo codice
non è ancora caricato, o la riga non ha codice) viene disegnato come un anello vuoto, con la
spiegazione del debugger al passaggio del mouse. Ogni breakpoint è vuoto dall'inizio della
sessione finché il debugger non risponde, e i simboli tornano normali quando
la sessione termina.

## Gestire i breakpoint

Il simbolo di un breakpoint mostra il suo tipo con la forma oltre che con il colore: un punto per un
breakpoint semplice, un rombo per un logpoint, due barre «=» per un breakpoint con
una condizione o un numero di passaggi, un «1» per un
[breakpoint temporaneo](#temporary-breakpoints), una λ per un
[breakpoint nella lambda](#lambda-breakpoints), viola con un anello per un
[breakpoint di registrazione](#recording-breakpoints), una clessidra per un
[breakpoint attivato](#triggered-breakpoints), e grigio per uno disabilitato. I
[breakpoint di metodo e i watchpoint di campo](#method-breakpoints-and-field-watchpoints)
Java hanno simboli propri sulla riga del loro membro.
Il suo hover indica la condizione, il messaggio di log, il numero di passaggi e il gruppo, e dice quando è
disabilitato, rimosso dopo il primo arresto, registrato nella Cronologia di debug, o in attesa di un altro
breakpoint. Anche in Java un numero
di passaggi si ferma a quel passaggio: `3` si ferma la terza volta che la riga viene eseguita.

Fai clic destro su un simbolo per **Modifica breakpoint…**, **Abilita breakpoint** o
**Disabilita breakpoint**, **Rimuovi breakpoint**, **Aggiungi breakpoint attivato…**,
**Sposta breakpoint in un gruppo…** e **Breakpoint…**; su una riga che inizia una
lambda o, in JavaScript e TypeScript, una funzione, il menu ha anche
**Fermati sulla riga** e **Fermati nella lambda n** (vedi
[Breakpoint nelle lambda](#lambda-breakpoints)). Il menu contestuale dell'editor ha un
sottomenu **Breakpoint** con ogni azione sui breakpoint della riga: Attiva/disattiva
breakpoint, Attiva/disattiva breakpoint temporaneo, Attiva/disattiva breakpoint di registrazione, Attiva/disattiva
breakpoint nella lambda su una riga che inizia una lambda, Aggiungi logpoint, Aggiungi breakpoint
attivato, Modifica breakpoint, Sposta breakpoint in un gruppo, Abilita / disabilita
breakpoint, poi Breakpoint… e Silenzia breakpoint. Mentre il programma è
in pausa, il menu dell'editor ha anche Esegui fino al cursore,
[Forza esecuzione fino al cursore](/docs/debugging-values#force-run-to-cursor), Mostra valore al cursore,
[Valuta espressione](/docs/debugging-values#the-evaluate-window) e Aggiungi alle espressioni di controllo.

Fai clic sulla striscia del margine per attivare o disattivare un breakpoint; Shift+clic per aggiungere un
[logpoint](#logpoints). Non si può impostare un breakpoint su una riga vuota o su una riga che contiene solo un
commento; la barra di stato lo dice. Rimuoverne uno è sempre possibile. Una riga con
solo una `}` di chiusura accetta un breakpoint.

Rimuovere un breakpoint che hai configurato non chiede nulla: uno con una condizione, un messaggio
di log, un numero di passaggi, un gruppo o un filtro, un breakpoint di metodo o un watchpoint
di campo con una condizione, oppure un
[breakpoint sulle eccezioni per tipo](#exception-breakpoints-by-type). La barra di stato
dice che è stato rimosso, e
[**Modifica: Annulla l'ultima rimozione**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, nel menu Modifica; nessun tasto finché non gliene assegni uno) rimette
l'ultimo com'era, con la sua condizione, il gruppo e i filtri. Fa lo
stesso per un'[espressione di controllo](/docs/debugging-values#watches) e un [valore fissato](/docs/debugging-values#pinned-values). Quando il breakpoint
non può tornare dov'era (il file è stato chiuso, la riga dice qualcos'altro,
o c'è un nuovo breakpoint su di essa), lo dice e non cambia nulla. Un breakpoint
semplice non viene registrato: un clic lo imposta di nuovo.

**Debug: Breakpoint…** (`C-c C-d l`; Ctrl+Shift+F8 nella mappa dei tasti IntelliJ,
⇧⌘F8 su macOS) elenca ogni breakpoint. Ogni riga ha il simbolo del margine per il suo tipo, il suo file,
la riga e il codice, e sotto ciò che fa (la sua condizione o il messaggio di log) e
la sua cartella, relativa al progetto (nessuna per un file nella radice del progetto), o con
la tua cartella home abbreviata in `~`. Senza breakpoint, l'elenco dice come impostarne
uno. Un breakpoint che ne attende un altro dice quale, come *Attende che
shelf.js:12 venga raggiunto*, e uno in un [gruppo](#breakpoint-groups) lo indica, come
*Gruppo: checkout*. Digita per filtrarlo, per file, codice o nome del gruppo; Invio salta
al breakpoint selezionato, Alt+E lo abilita o lo disabilita, Alt+D lo rimuove,
Alt+G attiva o disattiva il suo intero gruppo, e Alt+M li silenzia tutti. Questi tasti sono
propri dell'elenco in ogni mappa dei tasti: in Emacs, Alt+G qui non avvia i tasti di spostamento
`M-g`. I
[breakpoint di metodo e i watchpoint di campo](#method-breakpoints-and-field-watchpoints)
Java sono elencati dopo i breakpoint di riga.

**Debug: Silenzia breakpoint** (`C-c C-d m`) disattiva ogni breakpoint senza
rimuoverlo, finché non lo esegui di nuovo. Impedisce anche ai breakpoint sulle eccezioni di
fermare il programma; le tue scelte per le eccezioni intercettate e non intercettate tornano quando lo
disattivi. Mentre i breakpoint sono silenziati, ogni simbolo è sbiadito, l'hover di un simbolo dice
che nessuno di essi ferma il programma, Silenzia breakpoint è spuntato in
Esegui ▸ Breakpoint, e la riga di stato della finestra Debug dice «breakpoint silenziati».
Editora conserva la scelta per ogni progetto, quindi un progetto silenziato è ancora silenziato
quando lo riapri. **Debug: Abilita / disabilita breakpoint** (`C-c C-d t`)
attiva o disattiva il breakpoint della riga del cursore. Questi comandi si trovano in
**Esegui ▸ Breakpoint**.

## Logpoint

Un logpoint registra un messaggio ogni volta che la sua riga viene eseguita, e il programma prosegue
senza fermarsi, come una `print` che non devi aggiungere al codice e poi togliere
di nuovo. IntelliJ IDEA li chiama breakpoint non sospensivi con un messaggio di log,
e VS Code li chiama logpoint.

Per aggiungerne uno in un solo passo, fai **Shift+clic** sul margine dei breakpoint sulla riga,
come in IntelliJ, oppure esegui **Debug: Aggiungi logpoint…** (`debug.addLogpoint`;
`C-c C-d g` nella mappa dei tasti Emacs) sulla riga del cursore. Si trova anche nel sottomenu
**Breakpoint** del menu contestuale dell'editor e in **Esegui ▸ Breakpoint**. Un piccolo modulo,
*Aggiungi logpoint* con il file e la riga nel titolo, chiede solo il
**Messaggio di log**. Metti un'espressione tra graffe per includerne il valore:
`{item.name}: total = {total}`. Mentre il programma è in pausa, il campo completa
l'`{expression}` al cursore, come fa il modulo completo
[Modifica breakpoint](#edit-breakpoint).

![Il modulo Aggiungi logpoint — shelf.js:13 sopra l'editor: il codice della riga total += subtotal; sopra un campo Messaggio di log che contiene {item.name}: total = {total}, un suggerimento che dice che viene registrato ogni volta che la riga viene eseguita e il programma non si sospende, e i pulsanti Annulla e OK](/screenshots/docs/debug-add-logpoint.png "Aggiungi logpoint chiede solo il messaggio; le graffe includono un valore.")

OK trasforma la riga in un logpoint, disegnato come un rombo blu, e la barra di stato dice
che registra e non si sospende mai. OK è disattivato finché il messaggio è vuoto, così il
modulo non lascia mai un breakpoint che ferma il programma; Annulla non aggiunge nulla.
Su una riga che ha già un breakpoint, il modulo si apre con il suo messaggio attuale,
e OK cambia solo il messaggio: la sua condizione e il numero di passaggi restano.
Una riga senza codice viene rifiutata, come per un breakpoint. Un semplice clic sul
margine continua ad attivare o disattivare un breakpoint ordinario.

Ogni volta che la riga viene eseguita, il messaggio, con i valori compilati, compare nella
console della finestra Debug. Una condizione o un numero di passaggi, impostati in
**Modifica breakpoint**, decidono quali esecuzioni della riga registrano.

Un messaggio può anche dire dove è stato eseguito, con i token dei tracepoint di Visual Studio:
`$FUNCTION` per la funzione o il metodo, `$CALLER` per quella che l'ha chiamata,
`$CALLSTACK` per l'intero stack delle chiamate (un frame per riga, sotto il messaggio),
e `$TID` e `$TNAME` per l'id e il nome del thread, come in
`total = {total} in $FUNCTION, called from $CALLER`. Nessun debugger conosce questi
token, quindi un logpoint che ne usa uno mette brevemente in pausa il programma a ogni passaggio
mentre Editora scrive il messaggio, poi lo lascia proseguire.

![Una sessione JavaScript in pausa alla riga 20 di shelf.js, il rombo blu del logpoint alla riga 13, e la console della finestra Debug che mostra quattro righe registrate: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 e 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Ogni passaggio nel ciclo registra una riga nella console; il programma non si è mai fermato lì.")

Il debugger JVM proprio di Editora, che fa il debug di [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) e degli
[script Scala](/docs/scala#debugging), non supporta ancora i logpoint: un
logpoint lì non viene impostato, e il suo hover dice perché. netcoredbg, il debugger C#, non li registra da sé, quindi
lo fa Editora: a ogni passaggio il programma si mette brevemente in pausa, ogni `{expression}` viene
valutata dove si è fermato, il messaggio viene scritto nella console di debug, e
il programma prosegue. L'editor non viene portato alla riga, e la fermata non viene
conservata nella [Cronologia di debug](/docs/debugging-threads#debug-history).

## Breakpoint temporanei

Un breakpoint temporaneo viene rimosso una volta che il programma si ferma su di esso, quindi ferma
il programma una sola volta. **Debug: Attiva/disattiva breakpoint temporaneo**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 nella mappa dei tasti IntelliJ, ⌥⇧⌘F8 su macOS) agisce
sulla riga del cursore:

- su una riga senza breakpoint, ne aggiunge uno temporaneo;
- su una riga con un breakpoint ordinario, rende temporaneo quel breakpoint,
  mantenendone la condizione e il numero di passaggi;
- su una riga con un breakpoint temporaneo, lo rimuove.

Il comando si trova anche in **Esegui ▸ Breakpoint** e nel sottomenu **Breakpoint** del
menu contestuale dell'editor. In **Modifica breakpoint**, **Rimuovi dopo il primo arresto** trasforma qualsiasi breakpoint in uno
temporaneo, o viceversa.

Il punto di un breakpoint temporaneo porta un «1» (uno con una condizione o un numero di passaggi
mostra invece le barre «=»), e il suo hover e la sua riga in **Debug: Breakpoint…**
dicono *Rimosso dopo il primo arresto*. Quando il programma si ferma su di esso, Editora lo rimuove, anche
dalla sessione in corso, e la barra di stato dice *Breakpoint temporaneo della riga
N raggiunto e rimosso.* Un breakpoint temporaneo con una condizione o un numero di passaggi viene
rimosso solo quando ferma davvero il programma. Un logpoint non ferma mai il
programma, quindi non viene mai rimosso.

## Breakpoint di registrazione

Un breakpoint di registrazione conserva una fermata invece di restare fermo. Ogni volta che
viene raggiunto, la [Cronologia di debug](/docs/debugging-threads#debug-history) conserva quella fermata, con il suo stack delle chiamate,
i valori locali del frame fermato, le tue espressioni di controllo e i valori inline della riga,
e il programma prosegue subito. L'editor non salta alla riga, e la
console di debug annota ciascuna come *Sosta n registrata:* seguita dal punto in cui è avvenuta.
In seguito, Indietro, Avanti e Mostra cronologia del valore leggono le fermate registrate come
qualsiasi altra, così puoi seguire come è cambiato un valore nel corso di molti passaggi di un ciclo
senza eseguirli uno per uno. È ciò che fanno i tracepoint di Visual Studio e
i breakpoint non sospensivi di IntelliJ, con i valori conservati invece che
registrati nel log.

**Debug: Attiva/disattiva breakpoint di registrazione** (`debug.toggleRecordingBreakpoint`, in
**Esegui ▸ Breakpoint** e nel sottomenu **Breakpoint** del menu contestuale dell'editor) agisce
sulla riga del cursore:

- su una riga senza breakpoint, ne aggiunge uno di registrazione;
- su una riga con un breakpoint ordinario, fa registrare quel breakpoint,
  mantenendone la condizione e il numero di passaggi;
- su una riga con un breakpoint di registrazione, lo rimuove.

In **Modifica breakpoint**, **Registra e continua** trasforma qualsiasi breakpoint in uno di
registrazione, o viceversa. Un breakpoint di registrazione viene disegnato viola con un anello,
e il suo hover dice *Registrato nella cronologia di debug; il programma prosegue*. Una
condizione o un numero di passaggi decidono comunque quando registra. Un logpoint non ferma mai
il programma, quindi non registra nulla.

Una sessione registra al massimo 500 fermate. Dopo di che, un breakpoint di registrazione ferma
il programma come fa uno ordinario, e la barra di stato dice perché. Si ferma
come al solito anche quando la Cronologia di debug è disattivata in **Impostazioni → Debug →
Cronologia**, perché non c'è dove conservare la fermata.

## Breakpoint attivati

Un breakpoint attivato attende finché non viene raggiunto un altro breakpoint. Fino ad allora non
ferma il programma; da quel momento si ferma come qualsiasi altro breakpoint,
per il resto di quella sessione di debug. Nella sessione successiva attende di nuovo. Usane uno
quando una riga viene eseguita spesso ma conta solo dopo che è successo qualcos'altro: un
breakpoint in un ciclo che deve fermarsi solo dopo che è arrivata una certa
richiesta, per esempio. È il triggered breakpoint di VS Code, il
*Disable until hitting the following breakpoint* di IntelliJ IDEA e l'*Only
enable when the following breakpoint is hit* di Visual Studio.

**Debug: Aggiungi breakpoint attivato…** (`debug.addTriggeredBreakpoint`) agisce sulla
riga del cursore. Elenca gli altri breakpoint di riga, con il loro file, la riga e
il codice; scegli quello da attendere. La riga riceve un breakpoint se non ne ha,
e uno ordinario mantiene la sua condizione e il numero di passaggi. Il breakpoint che già
attende è spuntato, e sceglierlo di nuovo fa fermare il breakpoint come
al solito. L'elenco esclude qualsiasi breakpoint che attende, direttamente o tramite
altri, questo, così due breakpoint non si attendono mai a vicenda. Senza un
altro breakpoint da attendere, la barra di stato dice di impostare prima quello. Il
comando si trova nella palette, in **Esegui ▸ Breakpoint**, nel sottomenu **Breakpoint** del menu contestuale
dell'editor e nel menu del margine di un breakpoint. In **Modifica
breakpoint**, il campo **Attendi** fa lo stesso; scegli *Nessun altro
breakpoint* per smettere di attendere.

![shelf.js con breakpoint alle righe 12 e 13 e, alla riga 21, un breakpoint con una clessidra; sopra l'editor, l'elenco di Debug: Aggiungi breakpoint attivato… per la riga 21 con shelf.js:12 const subtotal = item.price * item.qty; spuntato e sotto shelf.js:13 total += subtotal;](/screenshots/docs/debug-triggered-breakpoint.png "Un breakpoint attivato alla riga 21 attende quello alla riga 12.")

Un breakpoint attivato porta una clessidra sul suo punto, e il suo hover dice
*Attende che shelf.js:12 venga raggiunto*. Mentre una sessione è in corso e il suo attivatore non è
ancora stato raggiunto, viene disegnato vuoto e il suo hover dice *In attesa: shelf.js:12 non è ancora
stato raggiunto in questa sessione*. Quando l'attivatore ferma il programma, la barra di stato
e la console di debug lo dicono, come *shelf.js:12 è stato raggiunto: il breakpoint che
lo attende ora si ferma*. Anche un [breakpoint di registrazione](#recording-breakpoints) può
essere un attivatore: registra la fermata e lascia fermare i breakpoint in attesa.

L'attesa è gestita da Editora, non dal debugger, quindi i breakpoint attivati
funzionano con ogni debugger che Editora esegue, e nei file che non sono aperti. Vengono
salvati con i breakpoint del progetto, e il legame tiene quando modifichi il file
e le righe si spostano. Se rimuovi il breakpoint che attende, un breakpoint
attivato diventa uno ordinario e si ferma subito. Solo i breakpoint di riga possono
essere attivatori; un [breakpoint di metodo o un watchpoint
di campo](#method-breakpoints-and-field-watchpoints) no.

## Filtri dei breakpoint

A un breakpoint su una riga attraversata da molti thread o chiamanti si può dire di fermarsi
solo per quelli che ti interessano, come fanno i filtri dei breakpoint di IntelliJ IDEA.
[Modifica breakpoint](#edit-breakpoint) ha tre campi per questo:

- **Solo nei thread:** si ferma solo nei thread il cui nome corrisponde, come
  `worker-*`.
- **Solo se chiamato da:** si ferma solo quando la funzione che ha chiamato questa
  corrisponde, come `OrderService.save`.
- **Solo sull'oggetto contrassegnato:** si ferma solo quando `this` (`self` in Python, Ruby
  e Rust, `$this` in PHP) è l'oggetto a cui hai dato quell'etichetta con
  [Contrassegna oggetto](/docs/debugging-values#marking-objects).

I pattern sono separati da virgole, `*` e `?` sono caratteri jolly, `!` prima di un
pattern lo esclude, e le maiuscole e minuscole non contano: `worker-*, !worker-0` è ogni
worker tranne il primo. Un breakpoint con filtri viene disegnato come condizionale, e
il suo hover e l'elenco dei breakpoint li indicano, come *Solo nei thread:
`worker-*`*.

I filtri vengono verificati da Editora, non dal debugger, quindi funzionano con
ogni linguaggio. A ogni passaggio Editora guarda il thread, il chiamante e
l'oggetto, e quando uno non corrisponde, lascia proseguire il programma senza mostrare la
fermata. Il [numero di passaggi](#edit-breakpoint) e il
[messaggio di log](#logpoints) di un breakpoint filtrato contano solo i passaggi che superano i filtri.

Per fermarti su un solo oggetto, contrassegnalo alla prima fermata del breakpoint: finché nessun oggetto
porta l'etichetta, il filtro di istanza lascia passare ogni passaggio, e una volta che uno
la porta, le fermate successive sono quelle di quell'oggetto.

## Gruppi di breakpoint

I breakpoint si possono mettere in gruppi con un nome, come in IntelliJ IDEA, e un intero gruppo
si può attivare o disattivare in un colpo solo: i breakpoint di un bug, o di una parte del
programma, possono restare impostati mentre lavori su qualcos'altro.

**Debug: Sposta breakpoint in un gruppo…** (`debug.moveBreakpointToGroup`) chiede
il gruppo del breakpoint della riga del cursore: scegli uno dei gruppi esistenti,
digita un nuovo nome, o lascia vuoto per nessuno. Si trova in **Esegui ▸ Breakpoint**, nel
sottomenu **Breakpoint** del menu contestuale dell'editor e nel menu del margine di un breakpoint. Su
una riga senza breakpoint, la barra di stato lo dice. In **Modifica breakpoint**,
il campo **Gruppo** fa lo stesso.

**Debug: Attiva/disattiva gruppo di breakpoint…** (`debug.toggleBreakpointGroup`)
elenca i gruppi, ciascuno con il numero di breakpoint che contiene, spuntato (✓) quando sono
tutti attivi e contrassegnato con – quando lo sono solo alcuni. Scegliere un gruppo attiva tutti i suoi
breakpoint, o li disattiva tutti quando sono già tutti attivi. Una sessione in corso viene
informata subito. Seguono anche i breakpoint nei file che non sono aperti, e così i
breakpoint di metodo e i watchpoint di campo entrati in un gruppo da
[un file importato](#exporting-and-importing-breakpoints).

In **Debug: Breakpoint…**, ogni riga indica il suo gruppo, digitare il nome di un gruppo
ne elenca i breakpoint, e Alt+G attiva o disattiva il gruppo della riga selezionata.

![L'elenco Breakpoint sopra shelf.js: shelf.js:12 e shelf.js:13, vuoti, contrassegnati Disabilitato · Gruppo: checkout, e shelf.js:21 contrassegnato Attende che shelf.js:12 venga raggiunto · Gruppo: report; la riga dei tasti termina con Alt+G gruppo sì/no e Alt+M silenzia tutti](/screenshots/docs/debug-breakpoint-groups.png "L'elenco Breakpoint con il gruppo checkout disattivato.")

## Esportare e importare i breakpoint

**Debug: Esporta breakpoint…** (`debug.exportBreakpoints`) scrive i tuoi
breakpoint in un file che puoi conservare, o condividere con un collega, come fa
Export Breakpoints di Visual Studio. Quando alcuni breakpoint sono in gruppi, prima
chiede se scriverli tutti o solo quelli di un gruppo. Il file conserva di ogni
breakpoint la condizione, il messaggio di log, il numero di passaggi, le lambda, se registra o
viene rimosso dopo il primo arresto, il gruppo, e il breakpoint che attende, insieme ai
breakpoint di metodo e ai watchpoint di campo. I file all'interno del progetto vengono scritti
relativi a esso, così il file funziona in un'altra copia del progetto. Il codice di una
riga in un [file cifrato](/docs/encrypted-files) viene escluso.

**Debug: Importa breakpoint…** (`debug.importBreakpoints`) imposta di nuovo i breakpoint
di un file del genere. Ciascuno va sulla riga in cui si trova ora il suo codice, così le modifiche
fatte dopo l'esportazione non lo mettono sulla riga sbagliata. Una riga che ha già un
breakpoint mantiene il proprio, e i breakpoint in file che non ci sono vengono
saltati. La barra di stato li conta, come *5 breakpoint importati; 1 già
impostati, 0 in file non trovati.* Una sessione in corso riceve subito i breakpoint importati,
nei file aperti e in quelli chiusi. Un file che non è un file di breakpoint di Editora,
o uno scritto da un Editora più recente, viene rifiutato, e non viene importato nulla.

Entrambi i comandi si trovano in **Esegui ▸ Breakpoint** e nella palette.

## Breakpoint nelle lambda

In Java, un breakpoint di riga si ferma una volta, quando la sua riga viene eseguita, e mai dentro una
lambda su quella riga. Su `items.forEach(x -> System.out.println(x));`
si ferma prima che venga chiamato `forEach`, non ogni volta che viene eseguito il corpo della lambda, perché il corpo
viene eseguito più tardi, come codice a sé. Un breakpoint nella lambda si ferma lì. In JavaScript
e TypeScript vale lo stesso per le arrow function e le function expression:
su `items.filter((item) => item.price < 1)`, un breakpoint nella lambda si ferma in
`item.price < 1` una volta per ogni elemento.

**Debug: Attiva/disattiva breakpoint nella lambda** (`debug.toggleLambdaBreakpoint`) imposta un
breakpoint che si ferma dentro la lambda in cui si trova il cursore, o nella prima sulla
riga del cursore, ogni volta che il suo corpo viene eseguito, con i parametri della lambda in
Variabili. I suoi tasti sono Shift+F9 (⇧F9 su macOS) nelle mappe dei tasti VS Code, CUA e Sublime
Text e `C-c C-d S-l` nella mappa dei tasti Emacs. Si trova in
**Esegui ▸ Breakpoint**, e nel sottomenu **Breakpoint** del menu contestuale dell'editor su
una riga che inizia una lambda.

- Su una riga senza breakpoint, ne aggiunge uno che si ferma solo in quella lambda.
- Su una riga con un breakpoint, aggiunge quella lambda ai punti in cui si ferma.
- Su una lambda in cui il breakpoint si ferma già, toglie la lambda, e
  rimuove il breakpoint quando non si ferma da nessun'altra parte.

La barra di stato dice quale, come *Breakpoint nella lambda 1 alla riga 12.* Su una
riga che non inizia alcuna lambda, lo dice, e negli altri linguaggi dice che i breakpoint
nelle lambda sono per i file Java, JavaScript e TypeScript.

Fai clic destro sul punto di un breakpoint su una riga con lambda per scegliere dove si
ferma, in qualsiasi combinazione: **Fermati sulla riga** (**Debug: Attiva o disattiva Fermati sulla
riga**, `debug.toggleStopOnLine`, sulla riga del cursore), e **Fermati nella lambda 1**,
**Fermati nella lambda 2**… per ogni lambda che la riga inizia, numerate da sinistra,
ciascuna seguita dall'inizio della sua lambda.
Almeno una resta attiva: senza alcuna lambda spuntata, il breakpoint si ferma di nuovo sulla
riga.

![Shelf.java con un breakpoint alla riga 56, .filter(item -> item.price() < 1.0), con una λ sul suo punto, e il menu contestuale del punto: Modifica breakpoint…, Disabilita breakpoint, Rimuovi breakpoint, Fermati sulla riga non spuntato, Fermati nella lambda 1: item -> item.price() < 1.0) spuntato, e Breakpoint…](/screenshots/docs/debug-lambda-breakpoint.png "Un breakpoint nella lambda: la λ sul suo punto, e il menu che sceglie dove si ferma.")

Un breakpoint del genere porta una λ sul suo punto, e il suo hover dice *Si ferma anche nella
lambda 1* o *Si ferma solo nella lambda 1*. Mantiene la sua condizione, il numero di passaggi e il
messaggio di log per ogni punto in cui si ferma, e viene salvato con i breakpoint del
progetto. Le lambda vengono conservate in base al loro numero sulla riga, quindi modificare prima
nella riga non le fa perdere; quando la riga non ha più quella lambda, il
breakpoint si ferma invece sulla riga.

In JavaScript e TypeScript, le lambda di una riga sono le sue arrow function
(comprese quelle `async` e quelle con un tipo di ritorno TypeScript, come
`async (id): Promise<Item> => …`) e le function expression `function`
che non iniziano la riga, come una callback passata come
`function (item) { … }`. Una dichiarazione di funzione che inizia la sua riga non ha bisogno di un
breakpoint nella lambda: un breakpoint di riga lì si ferma già al suo interno. Le frecce dentro
stringhe, template literal e commenti non contano. Il breakpoint si ferma dove
inizia il corpo della funzione: l'espressione dopo `=>`, o la prima istruzione
dentro le sue graffe.

Java, JavaScript e TypeScript hanno i breakpoint nelle lambda. Gli altri linguaggi JVM
e gli altri debugger usano i breakpoint di riga.

## Breakpoint in linea

Un breakpoint di riga si ferma dove inizia la sua riga. Su `load(); render(items);`
si ferma prima che venga eseguito `load()`. Un breakpoint in linea si ferma invece in una posizione più avanti
nella riga: prima di `render(items)`, una volta che `load()` è stato eseguito.

**Debug: attiva/disattiva punto di interruzione in linea** (`debug.toggleInlineBreakpoint`) ne mette uno
al cursore. Si trova nel sottomenu **Breakpoint** del menu contestuale dell'editor nei file
Java, JavaScript e TypeScript, e nella palette dei comandi; non ha un
tasto proprio. Dove va dipende dal debugger:

- **Durante il debug con il debugger JavaScript, o con il debugger Java su una
  riga che ha già un breakpoint,** Editora chiede al debugger dove la
  riga può fermarsi. Il breakpoint va nell'ultima di quelle posizioni al cursore o
  prima di esso.
- **In JavaScript e TypeScript senza alcun debugger in esecuzione,** va all'inizio
  della parola al cursore. Il debugger lo sposta nel punto più vicino in cui
  può fermarsi quando la sessione parte.
- **In Java, con il cursore in una lambda,** è un
  [breakpoint nella lambda](#lambda-breakpoints) in quella lambda.
- **Gli altri linguaggi** richiedono un debugger in esecuzione che dica dove le sue righe possono
  fermarsi. Il debugger di Python e quelli di Rust/C/C++ (CodeLLDB, GDB) non riportano
  le colonne, quindi per ora questo vale per JavaScript, TypeScript e Java.

Su una riga senza breakpoint, ne aggiunge uno che si ferma solo lì. Su una riga
con un breakpoint, aggiunge quella posizione ai punti in cui si ferma. Di nuovo nella stessa
posizione, toglie la posizione, e rimuove il breakpoint quando non si
ferma da nessun'altra parte. La barra di stato dice quale, come
*Punto di interruzione in linea alla riga 12, colonna 9.*

Ogni posizione mostra un piccolo punto rosso nel codice, grigio mentre il breakpoint è
disattivato. Il punto del breakpoint nel margine porta la λ che hanno i breakpoint nelle lambda,
e il suo hover dice *Si ferma anche alla colonna 9* o *Si ferma solo alla colonna 9*.
Le posizioni vengono salvate con i breakpoint del progetto. Seguono ciò che digiti sulla
loro riga; una posizione dopo un a capo che digiti o elimini lì viene
scartata.

## Breakpoint di metodo e watchpoint di campo

In Java, un breakpoint può stare su un metodo o su un campo invece che su una riga.

**Debug: Attiva/disattiva breakpoint di metodo** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) ferma il programma quando si entra nel metodo in cui si trova il cursore,
prima che il suo corpo venga eseguito. Copre ogni overload con quel nome in quella classe, ma
non il metodo in una sottoclasse. **Debug: Attiva/disattiva watchpoint di campo**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) ferma il programma quando al
campo dichiarato sulla riga del cursore viene assegnato un valore, in qualsiasi istanza della classe.
Eseguili di nuovo sullo stesso metodo o campo per rimuoverli; la barra di stato dice
che cosa è stato aggiunto o rimosso. Entrambi si trovano in **Esegui ▸ Breakpoint**. La mappa dei tasti
IntelliJ IDEA non ha tasti per loro.

Lontano da un metodo o da un campo, ne chiedono uno per nome: la classe, `#`, e il
membro, come `com.example.Order#total` o `com.example.Order#count`. Il
prompt parte con la classe del cursore già compilata. Una classe annidata si scrive con
`$`, come in `com.example.Order$Line#price`. `com.example.Order::total` e
`com.example.Order.total()` vengono letti allo stesso modo.

Mentre il programma è in pausa, **Fermati quando il valore cambia** nel menu contestuale dell'albero
Variabili (`debug.watchSelectedField`) imposta un watchpoint di campo sul campo mostrato da una riga, come
un campo di `this` o di un oggetto che hai espanso. Una variabile locale non può essere
osservata, e la barra di stato lo dice.

I breakpoint di metodo e i watchpoint di campo vengono salvati per progetto con i breakpoint
di riga, e ogni sessione Java li riceve. **Debug: Breakpoint…** li elenca
dopo i breakpoint di riga, come *Breakpoint di metodo* o *Watchpoint di campo,
si ferma su: assegnazione*. Lì Alt+E ne abilita o disabilita uno, Alt+D lo rimuove,
e Invio apre il metodo o il campo, trovato tramite il language server Java.
**Silenzia breakpoint** li silenzia insieme agli altri, e
[Forza esecuzione fino al cursore](/docs/debugging-values#force-run-to-cursor) li oltrepassa. Quando uno ferma il programma,
la riga di stato della finestra Debug dice *Sospeso all'ingresso in un metodo* o
*Sospeso su un accesso a un campo*.

Ciascuno è segnato nel margine sulla riga di dichiarazione del suo membro, in un file Java
aperto: un punto con una freccia che vi entra per un breakpoint di metodo, sulla riga di
ogni overload in cui si ferma, e un punto con un occhio per un watchpoint di campo. Un
simbolo è dorato quando il breakpoint ha una condizione o un numero di passaggi, grigio quando
è disabilitato, e sbiadito mentre i breakpoint sono silenziati. Passaci sopra con il mouse per vedere che cos'è,
come il nome del metodo e *Breakpoint di metodo*; fai clic per rimuoverlo.
Fai clic destro per **Disabilita breakpoint** o **Abilita breakpoint**,
**Rimuovi breakpoint di metodo** o **Rimuovi watchpoint di campo**, e
**Breakpoint…**. Dalla tastiera, **Debug: Attiva o disattiva i punti di interruzione di metodo
della riga** (`debug.toggleMarkedMembersEnabled`) e **Debug: Rimuovi i punti di interruzione
di metodo della riga** (`debug.removeMarkedMembers`) agiscono sui simboli della
riga del cursore. Il simbolo segue il suo membro mentre modifichi. Quando una riga ha anche un
breakpoint di riga, il margine mostra il breakpoint di riga, e un clic su una riga
senza simbolo imposta comunque un breakpoint di riga.

![Shelf.java con il simbolo di un watchpoint di campo, un punto con un occhio, accanto alla riga 13, private final List\<Item\> items;, e il simbolo di un breakpoint di metodo, un punto con una freccia che vi entra, accanto alla riga 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Un watchpoint di campo segnato sul suo campo e un breakpoint di metodo sul suo metodo.")

I simboli vengono posizionati in base allo schema del file fornito dal language server Java, quindi
senza di esso non ce ne sono; i breakpoint fermano comunque il programma. Solo il
debugger Java ha breakpoint di metodo e watchpoint di campo.

## Breakpoint sulle eccezioni

**Debug: Breakpoint sulle eccezioni** (`debug.toggleExceptionBreakpoints`) elenca
i filtri di eccezioni del debugger per il linguaggio della sessione corrente (o
per quello del file attivo, quando non c'è alcuna sessione). Un segno di spunta indica quelli
attivi; sceglierne uno lo attiva o lo disattiva, anche durante una sessione.

| Linguaggio | Filtri | Attivi all'inizio |
| --- | --- | --- |
| Python | Eccezioni sollevate, Eccezioni non intercettate, Eccezioni non intercettate nel tuo codice | Eccezioni non intercettate |
| Java | Eccezioni intercettate, Eccezioni non intercettate | nessuno |
| JavaScript | Eccezioni intercettate, Eccezioni non intercettate | nessuno |
| Groovy, Kotlin, Clojure, Scala | Eccezioni intercettate, Eccezioni non intercettate | Eccezioni non intercettate |
| Rust | Rust: on panic | Rust: on panic |
| C e C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | nessuno |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | nessuno |
| Dart e Flutter | Tutte le eccezioni, Eccezioni non intercettate | Eccezioni non intercettate |
| JavaScript in Firefox | Tutte le eccezioni, Eccezioni non intercettate, Debugger Statements | Debugger Statements |

Go non ne ha da scegliere: Delve si ferma da solo su un panic. Anche il debugger di Lua si ferma
da solo su un errore non intercettato. Elixir e PowerShell non ne hanno, e Bash
non ha eccezioni.

### Condizioni dei filtri di eccezioni

Alcuni debugger accettano una condizione sui propri filtri di eccezioni: per esempio
le eccezioni intercettate e non intercettate del debugger JavaScript.
**Debug: condizione del filtro eccezioni…** (`debug.exceptionFilterCondition`)
propone i filtri del debugger della sessione in corso che ne accettano una e chiede
la condizione, che il debugger verifica quando viene lanciata un'eccezione: si
ferma solo quando la condizione è vera. Ciò che una condizione può nominare dipende dal
debugger; il debugger JavaScript chiama l'eccezione `error`, come in
`error.name === "TypeError"` o `error.message.includes("timeout")`. Il prompt
riporta ciò che il debugger ha detto a Editora al riguardo. Dare una condizione a un filtro
disattivato attiva il filtro; una condizione vuota la cancella. L'elenco Breakpoint
sulle eccezioni mostra la condizione di ogni filtro dopo il suo nome, e le
condizioni vengono conservate con il progetto.

Non è la condizione di un
[breakpoint sulle eccezioni per tipo](#exception-breakpoints-by-type), che Editora
valuta nel frame che ha lanciato l'eccezione, per ogni debugger. Una condizione di filtro è
del debugger, quindi ce l'hanno solo i debugger che la offrono, e solo una volta avviata una
sessione Editora può sapere quali dei suoi filtri ne accettano una.

**Debug: Fermati sulle eccezioni intercettate** si ferma ovunque venga lanciata un'eccezione,
anche una che il programma intercetta. **Debug: Fermati sulle eccezioni non intercettate** si ferma su
un'eccezione che nessuno intercetta. Entrambi si trovano in Esegui ▸ Breakpoint, spuntati quando attivi,
e nel menu del pulsante ⚠ della barra degli strumenti della finestra Debug. Mentre uno dei due è
attivo, il ⚠ è disegnato nel colore di evidenziazione, e il suo tooltip dice quali sono attivi.
Agiscono sul linguaggio della sessione in corso, altrimenti su quello del file attivo, ed
Editora conserva la tua scelta per ogni progetto. Per fermarti solo su alcune classi di eccezioni
Java, elencale, separate da virgole, in **Punti di interruzione di eccezione: solo queste
classi** nella scheda Java di **Impostazioni → Debug** (per esempio
java.lang.IllegalStateException). Lasciato vuoto, entrambi si fermano su ogni eccezione.

A una fermata su un'eccezione, la riga che l'ha lanciata è disegnata in rosso, la
[scheda dell'eccezione](#exception-card) si apre sotto di essa, e il tipo e il
messaggio dell'eccezione sono la prima riga di Variabili.

Una sessione parte con i filtri che il suo debugger attiva per impostazione predefinita, quindi un
programma Python si ferma dove viene sollevata un'eccezione non intercettata, con il tipo e il messaggio
dell'eccezione nella finestra Debug e nella barra di stato. In
Python, anche `sys.exit()` con un codice diverso da zero conta come eccezione non intercettata;
Continua allora termina il programma. Editora conserva la tua scelta per ogni linguaggio e
ogni progetto.

## Breakpoint sulle eccezioni per tipo

Per fermarti solo su alcune eccezioni, indicane il tipo, come fanno i breakpoint
sulle eccezioni di IntelliJ IDEA. **Debug: Aggiungi breakpoint di eccezione…**
(`debug.addExceptionBreakpoint`, anche in **Esegui ▸ Breakpoint**) apre un modulo
con:

- **Tipo di eccezione**: un tipo, o pattern separati da virgole. `*` e `?` sono
  caratteri jolly e `!` prima di un pattern lo esclude, quindi `java.io.*`, `*Error`
  e `!InterruptedException` funzionano tutti. Un pattern corrisponde al tipo completo o alla sua
  ultima parte, quindi `KeyError` corrisponde al `KeyError` di Python. Vuoto è qualsiasi tipo.
- **Linguaggio**: il linguaggio delle cui eccezioni si tratta.
- **Condizione** (facoltativa): un'espressione valutata dove l'eccezione è stata
  lanciata. `KeyError` con `order.id == 42` si ferma sull'errore di quell'ordine e
  lascia passare il resto.
- **Attivo**.

Quando il programma è fermo su un'eccezione, il modulo propone il tipo di quell'eccezione.
Le sottoclassi non corrispondono da sole: indicale, o usa un pattern
come `*IOException`.

Il programma si ferma allora solo su un'eccezione che corrisponde; le altre passano.
Un'eccezione che nessuno intercetta si ferma sempre, e mentre **Fermati sulle eccezioni
intercettate** è attivo, ogni eccezione si ferma come prima. Se la condizione non può essere
valutata, il programma si ferma e la barra di stato dice perché.

I breakpoint sulle eccezioni sono elencati in **Debug: Breakpoint sulle eccezioni**, dopo
i filtri propri del debugger. Scegline uno per modificarlo, disattivarlo o rimuoverlo.
Vengono conservati per progetto, con gli altri breakpoint, e funzionano con ogni
linguaggio il cui debugger si ferma sulle eccezioni.

## Scheda dell'eccezione

Quando il programma si ferma su un'eccezione, una scheda si apre sotto la riga che l'ha
lanciata, una volta per fermata. Il suo titolo dice che tipo di fermata è:

- **Eccezione non gestita**, in rosso, per un'eccezione che nessuno intercetta;
- **Eccezione (gestita)** per una che il programma intercetta;
- **Eccezione** quando il debugger non dice quale. Il debugger Java lo
  dice.

Sotto il titolo ci sono il tipo dell'eccezione e il suo messaggio. Quando il debugger
li invia, la scheda elenca anche le eccezioni che l'hanno causata, ciascuna su una riga
**Causata da**, e lo stack trace. I debugger Python e JavaScript
li inviano; il debugger Java invia solo il tipo e il messaggio.

- **Copia** copia il tipo, il messaggio, le cause e lo stack trace; lo stesso
  fa **Debug: Copia l'eccezione** (`debug.copyException`).
- **Non fermarti sulle eccezioni gestite** compare su un'eccezione intercettata mentre
  **Fermati sulle eccezioni intercettate** è attivo, e lo disattiva, così il programma non
  si ferma più sulle eccezioni che intercetta.

La scheda non prende mai il focus, quindi la digitazione resta nell'editor. Esc nell'editor,
la ✕ della scheda o un clic in qualsiasi altro punto la chiudono, e lo stesso fanno Continua, un passo,
la scelta di un altro frame nello stack delle chiamate, o la fine della sessione. Segue la sua
riga quando scorri, e si chiude quando la riga esce dallo schermo.

**Debug: Mostra eccezione** (`debug.showException`, in **Esegui ▸ Debugger** mentre
il programma è in pausa) riapre la scheda. Se è mostrato un altro frame, torna
prima al frame che ha lanciato l'eccezione. Quando il programma non si è fermato su
un'eccezione, la barra di stato lo dice.
