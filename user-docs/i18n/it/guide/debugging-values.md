---
title: Passo passo e ispezione dei valori
description: "Avanzare passo passo, eseguire fino al cursore e tornare indietro; l'albero Variabili, le espressioni di controllo, la valutazione delle espressioni e i modi di vedere un valore."
source: 6388f083492c
---

Fa parte di [Debug](/docs/debugging), che avvia una sessione, descrive la finestra Debug ed elenca ogni comando del debugger.

## Passo passo

Scavalca, Entra ed Esci fanno avanzare il programma di una riga alla volta, Continua
lo esegue fino al breakpoint successivo, e Pausa lo ferma dove si trova; i loro tasti sono
in [Comandi e menu](/docs/debugging#commands-and-menus).

### Forza esecuzione fino al cursore

**Esegui fino al cursore** (`debug.runToCursor`) esegue il programma fino alla riga del cursore
e si ferma lì, a meno che un breakpoint lungo il percorso non lo fermi prima.
**Forza esecuzione fino al cursore** (`debug.forceRunToCursor`) esegue fino alla riga del cursore come Esegui fino al cursore, ma nessun
breakpoint o logpoint lungo il percorso lo ferma, in nessun file. I breakpoint sulle eccezioni
fermano comunque il programma. I breakpoint tornano attivi alla sosta successiva, ovunque
sia: la riga del cursore, un'eccezione o Pausa. I suoi tasti sono `C-c C-d S-u` nella
mappatura dei tasti Emacs e Ctrl+Alt+F9 (⌥⌘F9 su macOS) nella mappatura dei tasti IntelliJ IDEA;
è anche in **Esegui ▸ Passo passo** e, mentre il programma è in pausa, nel
menu contestuale dell'editor.

Mentre il programma è in pausa, puntare un numero di riga lo trasforma in una freccia,
e il suo tooltip indica la riga: fai clic per eseguire fino a quella riga, come fa Esegui fino al cursore,
o Shift+clic per arrivarci oltrepassando ogni breakpoint lungo il percorso, come fa Forza
esecuzione fino al cursore.

### Salta alla riga

**Salta alla riga** sposta il programma su un'altra riga senza eseguire il codice
intermedio. Richiede un debugger capace di farlo: debugpy di Python lo è. I debugger Java
e JavaScript non lo sono, e Salta alla riga dice allora che non è supportato.

### Durata dei passi

Dopo un passo o Continua, il tempo in cui il programma è stato eseguito prima di fermarsi appare
in tenue dopo la riga su cui si è fermato, come lo mostrano i PerfTips di Visual Studio.
**Mostra quanto è durato ogni passo**, in cima a **Impostazioni → Debug** (attivo per
impostazione predefinita), lo disattiva.

### Non entrare

**Non entrare**, in **Impostazioni → Debug**, elenca il codice che Entra
scavalca: un passo che vi arriva ne esce subito. Una voce può indicare:

- una classe o un pacchetto: `com.shop.util.*`
- un modulo: `requests`
- una funzione: `fmt.*`, `std::*`
- un file: `**/vendor/**`

`*` sta per qualsiasi testo. Ogni voce vale per un linguaggio o per tutti, e
ha il suo interruttore. **Aggiungi…**, **Modifica…** e **Rimuovi** cambiano l'elenco.

Per aggiungere il codice in cui ti trovi, fai clic destro su un frame nello stack delle chiamate e scegli
**Non entrare qui…** (`debug.dontStepIntoFrame`, anche in
**Esegui ▸ Passo passo**). Propone il codice del frame come lo chiama il suo linguaggio: la
classe in Java, il file in Python (o il pacchetto npm in JavaScript), il
pacchetto in Go e C#, o il namespace più esterno in C++ e Rust.

Un breakpoint dentro codice dell'elenco ferma comunque. I debugger Java, Python e
JavaScript, e quelli degli altri linguaggi JVM, saltano il codice da sé;
con Go, Rust, C e C++ e gli altri, Editora esce di nuovo quando un passo
vi arriva.

### Passi all'indietro

In una sessione che può eseguire il programma all'indietro, la finestra Debug ha due
pulsanti in più: **Passo indietro** (`debug.stepBack`) torna indietro oltre l'ultima istruzione, con le
variabili com'erano prima di essa, e **Continua all’indietro**
(`debug.reverseContinue`) esegue all'indietro fino al breakpoint precedente, o fin dove
il programma è stato registrato. Entrambi sono anche in **Esegui ▸ Passo passo** e,
nella finestra Debug, sui tasti `b` e Shift+C. A differenza della
[Cronologia di debug](/docs/debugging-threads#debug-history), che mostra una sosta com'era senza toccare
il programma, questi riportano indietro il programma stesso, e da lì puoi di nuovo avanzare
in avanti.

Per C e C++ in debug con **GDB** (**C and C++ debugger** nella
[scheda Rust, C e C++](/docs/c-cpp#debugging) di **Impostazioni → Debug**), attiva
**Registra l’esecuzione** (`debug.toggleRecording`, un pulsante interruttore nella finestra
Debug e in **Esegui ▸ Passo passo**) mentre il programma è in pausa. GDB registra il programma da lì, la riga di
stato della finestra Debug dice *registrazione*, e Passo indietro e Continua all’indietro ripercorrono
ciò che è stato eseguito da allora. Eseguilo di nuovo per fermare la registrazione. La registrazione rallenta molto
il programma, quindi attivala appena prima della parte che vuoi rivedere, non
all'inizio. Il registratore di GDB non richiede nulla da installare, e registra fino a
200.000 istruzioni macchina per impostazione predefinita. In una sessione GDB, Passo indietro e
Continua all’indietro ci sono fin dall'inizio ma restano disabilitati finché Registra l’esecuzione
non è attivo.

Un debugger che dichiara di saper tornare indietro da sé viene usato così com'è: i pulsanti
compaiono nelle sue sessioni, e Registra l’esecuzione non serve. In una sessione che
non può eseguire all'indietro, i comandi sono in grigio nella palette dei comandi e dicono
perché.

## Ispezionare i valori

La riga su cui il programma è fermo è ambra, con una freccia nel margine, e
viene portata in vista sotto qualsiasi intestazione fissa. I valori in linea appaiono solo sulle
righe fino alla riga della sosta. Quando il language server del file sa dire
quali valori vanno su quali righe (gli inline value LSP, che il server C# di Roslyn
offre quando lo imposti come server C#; la maggior parte dei server non lo fa ancora),
Editora mostra i valori del server invece della propria stima.
Le espressioni che indica vengono mostrate solo quando valutarle non può cambiare il tuo
programma. Passare il mouse su un nome ne mostra il valore quando il
mouse si ferma; i nomi nei commenti e nelle stringhe vengono saltati. **Debug: Mostra valore al
cursore** (`C-c C-d v`) fa lo stesso dalla tastiera.

Un valore semplice, come un numero, viene mostrato su una riga. Un oggetto, un array o una
collezione viene mostrato come un albero che si apre con il primo livello espanso; espandi una
riga per vederne i campi o gli elementi. Una `String` Java mostra tutto il suo testo,
a capo, sotto una riga che ne indica la lunghezza, con un pulsante **Copia valore**. Un
array grande arriva una pagina alla volta: la sua ultima riga è "Mostra altri N…". Fai clic destro su una
riga per **Copia valore**, **Aggiungi alle espressioni di controllo** e **Fissa alla riga**, che
[fissa](#pinned-values) la sua espressione alla riga per cui si è aperto il popup; il
menu di un valore su una riga ha Copia valore e Fissa alla riga. Il popup si chiude con Esc o quando il mouse ne esce. Quando lo apri
con Mostra valore al cursore, la tastiera lo controlla finché è aperto:

| Tasto | Azione |
| --- | --- |
| Up / Down | Spostarsi tra le righe |
| Right | Espandere la riga |
| Left | Comprimere la riga, o passare al suo genitore |
| Enter | Espandere o comprimere la riga, o caricare la pagina successiva su "Mostra altri N…" |
| Shift+Enter | Aggiungere l'espressione della riga alle espressioni di controllo |
| Ctrl+C (⌘C su macOS) | Copiare il valore della riga |
| Esc | Chiudere il popup |

Qualsiasi altro tasto chiude il popup e fa la sua solita azione nell'editor. Quando il
popup è stato aperto con il mouse, qualsiasi tasto lo chiude.

Le emoji e gli altri caratteri fuori dal Basic Multilingual Plane appaiono come
scritti nei valori delle stringhe Java: in Variabili, nelle espressioni di controllo, nel popup al passaggio del mouse e
nei valori in linea. Resta un limite, dovuto a un bug nel debugger del language server
Java: una stringa costruita da una valutazione, come `name + "!"`, e il
testo dentro un risultato di `toString()` possono ancora mostrare tali caratteri alterati.

Dopo un passo o qualsiasi altra sosta, un valore in Variabili o Espressioni di controllo cambiato
dalla sosta precedente viene **evidenziato**: la sua riga è colorata e il valore è in
grassetto, mantenendo i suoi colori. Ogni frame viene confrontato con ciò che lo stesso frame
mostrava alla sosta precedente, quindi dopo essere uscito da una chiamata, le
variabili del chiamante vengono confrontate con com'erano prima della chiamata. Una variabile che
prima non c'era, come una appena dichiarata, non viene evidenziata, e una nuova
sessione inizia senza nulla da confrontare. Scegliere un altro frame e tornare,
o impostare un valore, mantiene le evidenziazioni della sosta corrente.

### L'albero Variabili

Nell'albero Variabili, il menu contestuale ha **Copia valore** (una stringa viene
copiata senza virgolette e sequenze di escape), **Copia nome**, **Copia come espressione**,
**Aggiungi alle espressioni di controllo**, che aggiunge l'intera espressione della riga, come
`order.items`, **Imposta valore…**, **Vai al sorgente del tipo**,
[Vai all’indice…](#long-lists-and-arrays) su un elenco o un array lungo, in Java
[Fermati quando il valore cambia](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) su un
campo, [Contrassegna oggetto…](#marking-objects) su un oggetto,
[Visualizza come](#viewing-a-string-as-json-xml-or-text) su una stringa, e **Mostra
i numeri in esadecimale**. Ctrl+C (⌘C su macOS) copia il valore selezionato, e Delete rimuove
l'[espressione di controllo](#watches) o il risultato della valutazione selezionato.

**Copia come espressione** copia ciò che dà il valore nel codice fermo, come lo
chiama il debugger stesso: `items.get(0)` in Java o `d['k']` in Python, invece
di `items[0]`. Aggiungi alle espressioni di controllo, Imposta valore e Visualizza come usano la stessa
espressione. **Vai al sorgente del tipo** apre la classe che il valore ha davvero, che
può essere una sottoclasse del tipo della variabile, nel tuo codice o in quello del JDK; è
offerto dove il language server del file sa trovare un tipo per nome.

Ognuna di queste voci è anche un comando che agisce sulla riga selezionata, quindi le si può
assegnare un tasto in Impostazioni → Mappature tasti: **Debug: Copia il valore selezionato**
(`debug.copySelectedValue`), **Debug: Copia il nome selezionato**
(`debug.copySelectedName`), **Debug: Copia la variabile selezionata come espressione**
(`debug.copySelectedExpression`), **Debug: Aggiungi la selezione alle espressioni di controllo…**
(`debug.watchSelected`) e **Debug: Vai al sorgente del tipo del valore selezionato**
(`debug.jumpToSelectedType`); i comandi delle altre voci sono indicati nelle loro
sezioni più sotto.

In Java, **Imposta valore…** imposta direttamente un numero, un booleano, un carattere o una String,
e una variabile `Integer`, record o enum assegnando ciò che digiti come
espressione, come `Color.RED`.

In Java, un oggetto la cui classe ha un proprio `toString()`, come un record, un
enum o una data, mostra quel testo dopo il suo tipo, per esempio
`Main$Point@17 "Point[x=3, y=4]"`, e si espande comunque nei suoi campi. Un numero
boxed, come un `Integer`, mostra solo il suo valore: `42`. Una lambda si legge
`lambda@19`. Variabili, espressioni di controllo, valori in linea e popup al passaggio del mouse mostrano tutti
i valori in questo modo. Una riga di Variabili mostra al massimo 200 caratteri di un valore; Mostra
valore e Copia valore danno il testo intero.

Ogni `toString()` è codice del tuo programma, eseguito una volta per oggetto a ogni sosta,
quindi una sosta concede loro 1,5 secondi in tutto. Una riga il cui `toString()` non ha
risposto entro quel tempo dice *(toString() non ancora caricato: fai clic per caricarlo)*, e si carica
quando ci fai clic, premi Enter su di essa o la espandi. Dopo Pausa, gli oggetti si leggono
`Type@id` con *(toString() non disponibile dopo Pausa)*. Finché un `toString()`
non è terminato, il debugger non accetta altre richieste, e la barra di stato lo
dice: attendi, o premi Interrompi. **Mostra i valori di toString()** nella scheda Java di
**Impostazioni → Debug** (attivo per impostazione predefinita) disattiva queste chiamate: gli oggetti si
leggono allora `Type@id`, dalla sessione di debug successiva.

### Automatiche

A ogni sosta, la fine della vista Variabili ha un elenco **Automatiche**, come quello di Visual
Studio: aprilo per vedere i valori delle variabili e dei campi usati sulla
riga in cui il programma si è fermato e sulla riga precedente. Una volta aperto, resta
aperto da una sosta all'altra. Funziona con ogni debugger che Editora esegue.

### Valori restituiti

Quando un passo lascia una funzione, Variabili mostra ciò che la funzione ha restituito,
per primo tra le variabili locali del chiamante, come `(return) name`. Funziona in Python, e in
Kotlin, Groovy e Clojure con il debugger JVM di Editora, per la funzione da cui
esci. Il debugger di JavaScript mostra un proprio "Return value".

### Lo stack delle chiamate

L'elenco dei thread omette i thread di servizio della JVM stessa e mette per primo il
thread fermo, segnato "(in pausa)". La [vista Thread](/docs/debugging-threads#threads-view)
mostra tutti i thread insieme. Dopo la fine del programma, la riga di stato
mantiene "Terminato con codice N".

Uno stack profondo elenca prima i suoi 50 frame più in alto, poi una riga come
*… altri 250 frame (fai clic per mostrarli)*: sceglierla elenca i frame sottostanti,
fino a 1.000 in tutto. Avanzare passo passo resta rapido in una ricorsione profonda o nello stack di un framework.

**Copia stack delle chiamate**, nel menu contestuale dello stack delle chiamate, copia l'intero stack del
thread mostrato come testo (i frame non ancora elencati vengono recuperati prima), pronto da incollare in una segnalazione di bug o in una chat.
Ctrl+C (⌘C su macOS) nello stack delle chiamate fa lo stesso. Vengono copiati anche i frame raggruppati in
una riga. Il testo si legge come uno stack trace Java: il nome del thread,
poi una riga per frame, dal frame più in alto:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Un frame senza file sorgente viene copiato con il solo nome.

### Valutare le espressioni

Mentre il programma è in pausa, un'espressione può essere valutata nel frame
selezionato nello stack delle chiamate, come in IntelliJ IDEA: nel campo in cima a
Variabili, in una finestra Valuta, o con Alt+clic nell'editor. 
Un'espressione può chiamare un metodo, come `items.add(7)`, e la chiamata viene eseguita nel
tuo programma. Dopo una valutazione, Variabili, espressioni di controllo e valori in linea vengono
recuperati di nuovo, così un'assegnazione come `count = 5` si vede subito. 
Un'espressione che lancia un'eccezione dice cosa ha lanciato, come *The expression threw
NullPointerException in length()*.

Le espressioni vengono valutate solo a una sosta. Mentre guardi una sosta precedente nella
[Cronologia di debug](/docs/debugging-threads#debug-history), i campi dicono di tornare prima alla sosta
attuale. Un passo premuto mentre è in corso una valutazione viene rifiutato, e la barra di stato
dice perché.

#### Il campo di valutazione in Variabili

Le Variabili della finestra Debug iniziano con un campo di valutazione. Digita un'espressione
e premi Enter: il suo risultato è la prima riga dell'albero, e un oggetto, un elenco
o una mappa si apre sotto di esso, una riga per campo o elemento. Quelle righe funzionano come qualsiasi
altra riga di Variabili, con **Imposta valore…**, **Copia valore**, **Copia nome** e
**Aggiungi alle espressioni di controllo** nel loro menu contestuale. Il risultato resta finché il
programma non va avanti; **Rimuovi il risultato**, nel menu della riga del risultato, o Delete su di essa,
lo rimuove prima (`debug.clearResult`).

Il pulsante accanto al campo aggiunge l'espressione alle [Espressioni di controllo](#watches), così puoi
seguirla a ogni sosta (`debug.watchEvaluated`). **Debug: Vai al campo di valutazione**
(`debug.focusEvaluate`) porta la tastiera nel campo da qualsiasi punto.

#### La finestra Valuta

**Debug: Valuta espressione** (`debug.evaluate`: Alt+F8 nella mappatura dei tasti IntelliJ IDEA,
`C-c C-d x` in Emacs, e nel menu contestuale dell'editor mentre il
programma è in pausa) apre una finestra **Valuta**. Si apre con la selezione,
o l'espressione al cursore, pronta da valutare o da sovrascrivere. La finestra
non è modale: tienila accanto all'editor mentre avanzi, o aprine diverse
insieme, ciascuna con la propria espressione.

Enter, o il pulsante **Valuta**, mostra il risultato sotto come un albero, che
si apre come quello in Variabili, con Copia valore, Copia nome e Aggiungi alle espressioni di controllo
sulle sue righe. Un errore mostra al suo posto il motivo dato dal debugger. La riga
accanto ai pulsanti, *Valuta in …*, indica il frame in cui la finestra valuta,
con la sua riga e il suo file. Mentre il programma è in esecuzione, la riga dice che non è in pausa e Valuta è
in grigio. **Aggiungi alle espressioni di controllo** aggiunge l'espressione alle Espressioni di controllo, e il
pulsante Cronologia accanto al campo (`debug.evaluateHistory`) elenca le tue ultime espressioni; scegline una per rimetterla
nel campo. Esc o **Chiudi** chiude la finestra. Dopo che il programma è andato
avanti, l'ultimo risultato si può ancora leggere ma non espandere; valuta di nuovo per la
nuova sosta.

Per digitare invece nel campo di valutazione in Variabili, usa
[Vai al campo di valutazione](#the-evaluate-field-in-variables).

#### Digitare un'espressione

Il campo di valutazione e il campo della finestra Valuta sono piccoli editor di codice:

- Sono **evidenziati** nel linguaggio in cui il programma è fermo.
- Accettano i tasti di movimento e di modifica della tua **mappatura dei tasti**. Nella mappatura dei tasti Emacs
  sono `C-a` e `C-e`, `M-f` e `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` e `C-y`, e `C-/` per annullare.
- Il **completamento** elenca ciò che il debugger sa completare: premi Ctrl+Space, o
  digita `.` (vedi sotto).
- Condividono una sola **cronologia**, conservata tra le sessioni. Up e Down riportano
  le espressioni valutate prima; in Emacs, lo fanno anche `C-p` e `C-n` alla
  prima e all'ultima riga, e così `M-p` e `M-n`.
- **Shift+Enter**, o il pulsante di espansione accanto al campo, lo trasforma in un frammento
  di codice di più righe, dove Enter inizia una nuova riga e **Ctrl+Enter**
  valuta.

Java e JavaScript danno il valore di un frammento: `int x = 2; return x * 3;` in
Java, o `let x = 2; x * 3` in JavaScript, mostra 6. Python esegue un frammento ma
non mostra alcun valore; valuta un'espressione da sola per vederne uno.

Mentre il programma è in pausa, il **completamento** funziona nel
[campo di valutazione](#the-evaluate-field-in-variables) sopra Variabili, nella
[finestra Valuta](#the-evaluate-window), nel campo di input della console di debug, nelle
richieste Aggiungi e Modifica espressione di controllo, e nella condizione e nel messaggio di log di un breakpoint.
Premi Ctrl+Space, o digita `.`, per elencare ciò che il debugger sa completare nel
frame fermo. Continua a digitare per restringere l'elenco, usa Up e Down per muoverti,
Enter o Tab per inserire la voce selezionata, ed Esc per chiuderlo. In un campo che
valuta, Enter inserisce la voce e non valuta ancora. In un messaggio di log viene completata solo la parte `{expression}` al cursore.
Quando il programma non è in pausa, Ctrl+Space dice sotto il campo che il
completamento richiede una pausa. La condizione di un breakpoint viene completata rispetto al
frame in cui il programma è fermo, non alla riga del breakpoint stesso.

#### Valutazione rapida

Mentre il programma è in pausa, fai **Alt+clic** su un'espressione nell'editor per
valutarla subito. Un clic su un nome lo valuta con i nomi che lo precedono, come
fa il passaggio del mouse: `order.total` per il `total` di `order.total`, e `order`
da solo per `order`. Un clic sul nome di un metodo include la chiamata e i suoi
argomenti, quindi su `get` in `list.get(i + 1)` esegue `list.get(i + 1)`, cosa che
il passaggio del mouse non fa mai. Alt+clic dentro una selezione valuta invece la selezione.
Il valore appare nello stesso
popup del [passaggio del mouse](#inspecting-values), come un albero per un oggetto, e 
un'espressione che fallisce mostra il motivo dato dal debugger. A differenza del passaggio del mouse, la Valutazione
rapida esegue codice, quindi una chiamata che valuta ha i suoi effetti. **Debug: Valutazione
rapida al cursore** (`debug.quickEvaluate`) fa lo stesso dalla tastiera,
per la selezione o l'espressione al cursore.

#### Tempo massimo

Un'espressione che chiama una funzione che non ritorna mai, in un'espressione di controllo, nella
console di debug o in un passaggio del mouse, terrebbe il programma in pausa per sempre. Con GDB e il
debugger di Python, la chiamata viene fermata dopo un tempo massimo: il programma resta
in pausa sulla stessa riga, e l'espressione successiva viene valutata lì. Impostalo
con **Tempo massimo** in **Valutazione delle espressioni** in
**Impostazioni → Debug**: 10 s per impostazione predefinita, oppure 5 s, 30 s, 60 s, 300 s, o
**Quello di ogni debugger**. Vale dalla sessione successiva.

CodeLLDB ferma da sé una chiamata del genere in un'espressione di controllo o in un passaggio del mouse. I debugger
Java, JavaScript e Go non hanno un limite da impostare: dopo 30 secondi Editora
smette di aspettare e dice che il programma sta ancora eseguendo l'espressione.

### Espressioni di controllo

Un'espressione di controllo è un'espressione valutata a ogni sosta ed elencata sotto **Espressioni di controllo**
in Variabili. Aggiungine una con **Aggiungi alle espressioni di controllo** nel menu di una riga di Variabili, il
pulsante accanto al [campo di valutazione](#the-evaluate-field-in-variables), la
finestra Valuta, il menu contestuale dell'editor in pausa (**Debug: Aggiungi
l'espressione al cursore alle espressioni di controllo…**, `debug.addWatchAtCaret`), o
*Debug: Aggiungi espressione di controllo* (`C-c C-d w`). Delete, o **Debug: Rimuovi l'espressione di controllo selezionata**
(`debug.removeSelectedWatch`), rimuove l'espressione di controllo selezionata, e
[Annulla l'ultima rimozione](/docs/undo-history#undo-last-removal) la rimette al suo posto, in pausa
o no. **Modifica controllo…** (`debug.editSelectedWatch`) ne cambia l'espressione.

Il menu contestuale di una riga delle espressioni di controllo ha:

- **Sospendi espressione di controllo**: l'espressione resta elencata, segnata *(sospesa)*, ma non viene
  valutata a ogni sosta. Usalo per un'espressione lenta o che ti
  serve solo ogni tanto. **Riprendi espressione di controllo** la valuta di nuovo a ogni sosta.
  Un'espressione sospesa resta sospesa nelle sessioni successive. Entrambi sono
  `debug.pauseSelectedWatch`.
- **Valuta una volta** (`debug.evaluateSelectedWatchOnce`), su un'espressione sospesa
  mentre il programma è in pausa: la valuta per la sosta mostrata, e resta
  sospesa.
- **Imposta valore…**, mentre il programma è in pausa e l'espressione ha un valore: dà
  all'espressione un nuovo valore, come una variabile, un campo o un
  elemento. La richiesta parte dal valore attuale, e ogni espressione di controllo e valore
  mostrato viene poi valutato di nuovo. Python e JavaScript impostano l'espressione
  stessa; Java, Go e C e C++ impostano la variabile che l'espressione indica, e Java
  valuta un'assegnazione per un campo come `o.n`.
- **Rimuovi tutte le espressioni di controllo**, anche sull'intestazione Espressioni di controllo: rimuove ogni espressione.

### Valori fissati

Un valore fissato è un'espressione tenuta su una riga e mostrata alla fine di quella
riga a ogni sosta, come i DataTip fissati di Visual Studio e le inline
watch di IntelliJ, così puoi seguirla accanto al codice invece che in Espressioni di controllo.

**Debug: Fissa il valore alla riga** (`debug.pinValue`, in **Esegui ▸ Debugger**) fissa la
selezione, o l'espressione al cursore, alla riga del cursore. Senza nessuna delle due,
chiede un'espressione. Eseguirlo di nuovo sulla stessa espressione la sblocca.
**Fissa alla riga** nel menu contestuale del [popup del valore](#inspecting-values),
mostrato come *Fissa `total` alla riga 12*, fissa l'espressione del popup alla riga per cui si è
aperto (`debug.pinShownValue`). Una riga contiene al massimo quattro valori fissati. **Debug: Rimuovi i valori fissati
sulla riga** (`debug.unpinLine`) rimuove ogni valore fissato alla riga del cursore. La
barra di stato dice cosa è stato fissato o rimosso, e
[Annulla l'ultima rimozione](/docs/undo-history#undo-last-removal) rimette un valore, o i valori di una
riga, che hai rimosso.

A ogni sosta, e quando scegli un altro frame, ogni valore fissato nei file aperti
viene valutato nel frame selezionato e disegnato dopo i valori che
l'editor mostra da sé, nel colore informativo:

```
◆ total = 3  ·  items.size() = 2
```

Un valore viene troncato a 60 caratteri. Uno che non si può valutare lì, come una
variabile fuori ambito, mostra *non disponibile:* e il messaggio del debugger. I
valori vengono cancellati mentre il programma è in esecuzione e quando la sessione termina.

![Shelf.java in pausa alla riga 52 in checkout, con total, subtotal e item.name() fissati alla riga 54, la graffa di chiusura del ciclo, che mostra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", e la finestra Debug sotto con lo stack delle chiamate e Variabili](/screenshots/docs/debug-pinned-values.png "Tre valori fissati a una riga, valutati alla sosta.")

I valori fissati vengono conservati quando nessuna sessione è in corso, anche se appaiono solo mentre il programma è
in pausa. Seguono la loro riga mentre modifichi sopra di essa, vengono salvati con i
breakpoint del progetto, e tornano sulla loro riga quando il file si riapre.

### Filtrare le Variabili

Il campo **Filtra** accanto all'intestazione Variabili restringe ogni ambito alle
variabili il cui nome contiene ciò che digiti, senza distinguere maiuscole e minuscole: `id` mantiene `id`,
`userId` e `ID_PREFIX`. Le righe che arrivano dopo, come la pagina successiva di un
ambito, vengono filtrate man mano. Le espressioni di controllo non vengono mai filtrate. Nel campo, Esc
lo svuota e Down passa all'albero Variabili.

### Elenchi e array lunghi

Un elenco o un array si apre 100 elementi alla volta in Variabili ed Espressioni di controllo; l'ultima
riga dice *Mostra altri N… (M rimanenti)*. Una volta aperto un elenco o un array con più di
100 elementi, il suo menu contestuale ha **Vai all’indice…**
(`debug.goToSelectedIndex`), che chiede
un indice da 0 all'ultimo e mostra gli elementi da lì, sempre 100 alla
volta. L'indice si può scrivere `250`, `[250]`, `1_000` o `1,000`. Vai
all'indice 0 torna all'inizio. Mentre guardi una parte di un elenco in questo modo,
gli altri suoi figli, come i campi di un elenco Java, vengono omessi.

### Valori esadecimali

**Debug: Mostra i numeri in esadecimale** (`debug.toggleHex`), anche in
**Esegui ▸ Debugger** e come voce di spunta nel menu contestuale dell'albero Variabili,
mostra
i valori interi in esadecimale in Variabili, nelle espressioni di controllo, nel popup al passaggio del mouse e nei valori
in linea, così `255` si legge `0xff`. Eseguilo di nuovo per tornare al decimale. I valori
vengono recuperati di nuovo subito, e l'impostazione vale per le sessioni successive finché non la
disattivi o esci da Editora. Il cambio non segna ogni numero come
[cambiato](#inspecting-values).

È il debugger a formattare i numeri: i debugger Java e Python lo fanno,
quello di JavaScript no, quindi i numeri di un programma JavaScript restano decimali. Anche CodeLLDB
e Delve lo ignorano; [Mostra valore come](#show-value-as) funziona con ogni
debugger.

### Mostra valore come

Fai clic destro su un numero intero in Variabili o in un'espressione di controllo e scegli **Mostra valore come ▸
Decimale**, **Esadecimale**, **Binario**, **Ottale** o **Carattere** per vedere quel
solo valore in quel modo, mentre gli altri restano come sono. **Come lo mostra
il debugger** torna indietro.

- Un numero negativo appare come il suo complemento a due per il suo tipo: `-42` come
  `int` è `0xffffffd6`. Un `char` mostra il suo codice.
- Scelto su un array o un oggetto, si applica ai numeri contenuti, tranne
  uno che abbia una scelta propria.
- La scelta vale alla sosta successiva e nella sessione successiva, finché la finestra
  non si chiude.
- **Copia valore** copia ciò che è mostrato.
- Su un valore che non è un numero, il sottomenu è in grigio e dice perché.

Funziona con ogni debugger. GDB e Delve non danno il tipo di un valore, quindi con
loro un numero negativo mantiene il segno, come `-0x2a`.

### Contrassegnare gli oggetti

**Contrassegna oggetto…**, nel menu contestuale di una riga di Variabili, di un'espressione di controllo o di un
[risultato di valutazione](#evaluating-expressions) che mostra un oggetto, dà a
quell'oggetto un'etichetta tua, come fa Mark Object di IntelliJ IDEA. La
richiesta parte dal nome della riga; digitane un altro, fino a 40 caratteri, e
premi Enter. L'etichetta appare allora tra parentesi quadre prima del valore dell'oggetto
ovunque quell'oggetto compaia nella sessione: in Variabili, nelle espressioni di controllo, nei risultati
di valutazione, nel popup del valore e nella [Cronologia di debug](/docs/debugging-threads#debug-history). Così quando lo stesso
oggetto ricompare in un'altra variabile, in un campo o in una collezione, puoi riconoscere
che è quello che hai contrassegnato. Su una riga contrassegnata il menu ha **Modifica contrassegno…** e
**Rimuovi contrassegno**, e una volta contrassegnato qualcosa, **Rimuovi tutti i contrassegni**. **Debug:
Contrassegna l'oggetto selezionato…** (`debug.markSelectedObject`) e **Debug: Rimuovi il contrassegno
dall'oggetto selezionato** (`debug.unmarkSelectedObject`) lo fanno per la riga selezionata.

![Shelf.java in pausa alla riga 48 in checkout, e sotto le Variabili della finestra Debug: l'espressione di controllo items.get(0) e la variabile locale item si leggono entrambe [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "L'oggetto contrassegnato come pencil, riconosciuto in un'espressione di controllo e in una variabile.")

Un oggetto viene riconosciuto dall'identità che il suo debugger mostra, quindi Contrassegna
oggetto è offerto dove il debugger ne mostra una: oggetti Java (`Item@11`),
oggetti Python con un indirizzo (`<Box object at 0x7f…>`), e puntatori nel
codice nativo, come C e C++. Il debugger JavaScript non mostra un'identità per
un oggetto, quindi gli oggetti JavaScript e TypeScript non si possono contrassegnare, e nemmeno
un numero o una stringa.

I contrassegni appartengono alla sessione di debug. Restano dopo Interrompi, così la Cronologia di debug
li mostra ancora, e vengono cancellati quando il programma viene di nuovo messo in debug, perché un
oggetto di un'esecuzione non è lo stesso oggetto nella successiva. Un'etichetta serve solo a mostrare
l'oggetto; non si può usare in un'espressione. *Referring
Objects* di IntelliJ IDEA non è offerto: il debugger Java non ha modo di trovare quali oggetti
fanno riferimento a un altro.

### Vedere una stringa come JSON, XML o testo

**Visualizza come ▸ JSON**, **Visualizza come ▸ XML** e **Visualizza come ▸ Testo**, nel
menu contestuale di una riga di Variabili, di un'espressione di controllo o di un risultato di valutazione che contiene una
stringa, aprono l'intero testo della stringa in una scheda in sola lettura, così puoi comprimerlo,
cercarlo e copiarlo. JSON e XML vengono impaginati ed evidenziati; Testo lo apre così
com'è. La scheda prende il nome dalla riga, come *order (JSON)*. Una stringa che
non è JSON o XML valido si apre come testo, e la riga di stato dice perché, come
*Non è JSON valido, quindi mostrato come testo: …*. I tre sono anche
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` e
`debug.viewSelectedAsText`, per la riga selezionata.

![Una scheda in sola lettura chiamata order (JSON) che mostra la stringa impaginata come JSON rientrato, con lines, sku, qty e total, e sotto la finestra Debug con Variabili filtrata su order, la cui riga dice '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "Una stringa JavaScript aperta con Visualizza come ▸ JSON.")

Il testo è quello della stringa stessa, senza le virgolette e le sequenze di escape che il debugger mostra,
e viene recuperato di nuovo per intero mentre il programma è in pausa, così una stringa
lunga che una riga tronca (JavaScript mostra circa 1.000 caratteri) si apre
completa. In una sosta precedente nella Cronologia di debug, apre ciò che quella sosta ha conservato.
L'XML viene letto senza il suo DTD e senza caricare nulla al di fuori del testo.

### Vedere una collezione come tabella

**Visualizza come tabella** (`debug.viewSelectedAsTable`), nel menu contestuale di una riga di
Variabili, di un'espressione di controllo o di un risultato di valutazione che contiene un elenco, un array, uno slice, un set
o una mappa, apre la collezione in
una finestra propria, come fanno IntelliJ IDEA e Visual Studio: una riga per ogni
elemento e una colonna per ciascuno dei suoi campi, così un elenco di ordini si legge come una
tabella dei loro id, clienti e totali. La prima colonna è l'indice
dell'elemento, o la chiave di una mappa; un elemento senza campi, come un numero, mostra il suo
valore. Le righe del debugger stesso sotto una collezione, come le *special
variables* di Python o il `length` di un array, vengono omesse.

- Fai clic sull'intestazione di una colonna per ordinare in base a essa. I numeri si ordinano per valore, quindi `10` viene
  dopo `9`.
- Il campo **Filtra le righe** mantiene le righe che contengono ciò che digiti in una qualsiasi
  cella.
- **Copia** (Ctrl+C) mette le righe selezionate, o tutte le righe mostrate, negli
  appunti come testo separato da tabulazioni, pronto da incollare in un foglio di calcolo.
- **Apri come CSV** (`debug.openTableAsCsv`) apre le righe mostrate in una scheda
  [CSV](/docs/csv).
- **Aggiorna** (`debug.refreshTable`) valuta di nuovo la collezione alla
  sosta corrente e mostra ciò che contiene ora; richiede il programma in pausa.

La tabella conserva i valori della sosta in cui è stata aperta, e la sua nota lo dice,
come *12 elementi, come a questo arresto.*, così puoi avanzare e confrontare. Una
collezione grande mostra i suoi primi 1.000 elementi, e la nota dice quanti
sono. Ogni collezione apre una propria finestra. I [renderer dei tipi](#type-renderers)
si applicano alle celle. Verificato con Python, Java e Go.

#### DataFrame e array numpy

In un programma Python, la voce si chiama **Mostra come DataFrame** su un DataFrame
o una Series pandas, e **Mostra come array** su un array numpy, come fa il visualizzatore
di dati di PyCharm. Apre le righe dei dati, non gli attributi dell'oggetto:

- Le colonne mantengono i loro nomi, e passare il mouse sull'intestazione di una colonna ne mostra il dtype.
  L'intestazione della finestra indica il tipo e la forma.
- Una Series, o un array a una dimensione, è una sola colonna di valori. I campi di un
  array strutturato sono le sue colonne.
- Un array con più dimensioni è disposto come righe dell'ultima, ogni riga
  indicata dagli indici che la precedono, come `(1, 2)`.
- Appaiono le prime 1.000 righe; **Carica altre** porta le 1.000 successive.

Filtro, ordinamento, Copia e Apri come CSV funzionano come per qualsiasi tabella, e Aggiorna rilegge
le prime righe mentre il programma è in pausa.

### Renderer dei tipi

Un renderer del tipo sceglie come il debugger mostra un valore di un tipo, come fanno i type
renderer di IntelliJ IDEA e i natvis di Visual Studio: un `Money` come `12.50 EUR`
invece di `Money@1f3a`, e, quando espanso, i campi o le espressioni che
contano invece di tutti i campi. I figli del debugger stesso restano sotto un'ultima
riga, **[Raw View]**.

Fai clic destro su un valore in Variabili e scegli **Personalizza la visualizzazione…**
(`debug.customizeSelectedRendering`) per crearne uno per il tipo di quel valore, o per cambiare quello che ha. Il modulo ha:

- **Tipo:** il nome del tipo, compilato dalla riga, come `com.shop.Money`
  o `Money`.
- **Linguaggio:** il linguaggio in debug a cui si applica, o **Qualsiasi linguaggio**.
- **Valore:** un'espressione per il valore mostrato sulla riga, come
  `this.amount + " " + this.currency`. Vuoto mantiene quello del debugger.
- **Figli:** un `name = expression` per riga, come
  `owner = this.owner.name`. Vuoto mantiene i figli del debugger.
- **Attivo**, per tenere un renderer senza usarlo.

Le espressioni sono scritte nel linguaggio del programma in debug e valutate dove
si è fermato, con `this` (o `self`) per il valore. Un valore di una sottoclasse ha il
suo tipo, quindi un renderer per `Item` non si applica a un `SpecialItem`. Un valore
o un figlio che non si può valutare mantiene il valore del debugger, o mostra il suo
messaggio.

I renderer sono elencati in **Impostazioni → Debug → Renderer dei tipi**, dove
**Aggiungi…**, **Modifica…** e **Rimuovi** li gestiscono. Si applicano in Variabili,
nelle [espressioni di controllo](#watches), nella [finestra Valuta](#the-evaluate-window), nel popup al
passaggio del mouse e in [Visualizza come tabella](#viewing-a-collection-as-a-table). Un'espressione di controllo o una
valutazione la cui espressione chiama un metodo o assegna non viene valutata una seconda
volta per il suo renderer, così non viene mai eseguita due volte. Impostare il valore di un
figlio di un renderer assegna alla sua espressione.

**Disattiva i renderer dei tipi** (`debug.muteRenderers`), nel menu contestuale dell'albero Variabili
e in **Esegui ▸ Debugger**, mostra ogni valore come lo fornisce il
debugger; eseguilo di nuovo per riattivare i renderer. Verificato con Java, Python e
Go.
