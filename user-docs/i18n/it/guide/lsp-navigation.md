---
title: Navigare e leggere il codice
description: "Vai alla definizione, riferimenti, simboli, gerarchia delle chiamate e dei tipi, hover, aiuto sulla firma, suggerimenti inline, code lens e diagnostica da un language server."
source: f992b4dadda2
---

Ciò che un [language server](/docs/lsp) aggiunge per orientarti nel codice e leggerlo.

## Navigazione

| Funzione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Vai alla definizione | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Anteprima definizione | `lsp.peekDefinition` | (palette) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Vai alla definizione in una divisione | `lsp.gotoDefinitionInSplit` | (palette) | — |
| Vai all'implementazione | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Vai alla definizione del tipo | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Vai alla dichiarazione | `lsp.gotoDeclaration` | (palette) | — |
| Trova riferimenti | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Vai al simbolo nell'area di lavoro | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Gerarchia delle chiamate | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Gerarchia dei tipi | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Problema successivo / precedente | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Mostra il problema al cursore | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** riporta
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

![Shelf.java con il cursore su discountFor e la finestra strumenti Riferimenti sotto: 2 riferimenti a discountFor in 2 file, uno in Shelf.java a 48:41 con la sua riga, e uno in ShelfTest.java](/screenshots/docs/lsp-references.png "Trova riferimenti in un progetto Java, raggruppati per file.")

Nelle finestre strumenti Riferimenti e Gerarchia il menu contestuale di una riga (o il
tasto Menu, Shift+F10) ha Apri e Copia, e il tasto Copia copia la riga selezionata;
i comandi sono Riferimenti: apri riferimento / copia riga
(`references.openSelected`, `references.copySelected`) e Gerarchia: apri
dichiarazione / copia nome (`hierarchy.openSelected`, `hierarchy.copySelected`).

I comandi di salto, dei riferimenti e di hover sono anche nel menu contestuale dell'editor
mentre un server è attivo, sotto un unico sottomenu **LSP**, e puoi fare
**Ctrl/Cmd-clic** su un simbolo per saltare alla sua definizione. **Vai all'implementazione**
e **Vai alla definizione del tipo** entrano in quel menu solo quando il server
li supporta, così non offre mai una voce inutile. **Vai al metodo padre** (menu Naviga,
e questo sottomenu per Java) salta da qualsiasi punto di un metodo, compresi il suo `@Override`
e il suo Javadoc, al metodo che sovrascrive o implementa. Questo include il metodo di una
classe anonima, ovunque la classe sia scritta: in un metodo, in un campo, in un
inizializzatore o in una costante enum. La gerarchia dei tipi completa ciò che al server
sfugge, così il metodo default di un'interfaccia e un metodo dichiarato da due interfacce hanno entrambi
una destinazione; di due in cui uno sovrascrive l'altro, viene
offerto il più vicino. Un metodo statico o privato, o un altro overload, non ha un metodo padre. In
una lambda va al metodo dell'interfaccia funzionale, in un costruttore al
costruttore padre che chiama (anche tramite `this(...)`), e da una classe ai suoi
supertipi, prima la superclasse e ciascuno indicato con il suo tipo (mai
`java.lang.Object`, come in IntelliJ). Su una classe anonima stessa (la sua intestazione,
dal nome del tipo alla sua `{`, o un campo al suo interno) apre il tipo che la classe
istanzia, anche per un tipo annidato scritto con `<>`, come
`new Outer.Mid.Sink<>() {…}` o un `Map.Entry` importato. Un commento subito sopra un
metodo, Javadoc o `//`, conta come parte del metodo. Più destinazioni aprono un selettore,
e funziona allo stesso modo in una scheda di sorgente di libreria.

Il sottomenu non cambia quali azioni un server fornisce. Un
server completo ne offre fino a otto. Raggrupparle mantiene taglia, copia, incolla
e i suggerimenti ortografici in cima al menu, e indica voci come
«Vai alla definizione» come provenienti dal language server.

Quando un'implementazione si trova nel JDK o in una dipendenza, Vai all'implementazione
elenca ogni implementazione in un selettore, ciascuna con il suo pacchetto e una classe
annidata con il suo nome (`AbstractList.SubList`), e apre quella che scegli come
sorgente in sola lettura.

**Trova riferimenti** e Vai all'implementazione elencano più risultati in una finestra
strumenti **Riferimenti** sfogliabile (`tool.references`), raggruppati per file con una riga e
un'anteprima; un risultato singolo salta direttamente lì. Quando il file ha una scheda aperta,
l'anteprima è la riga del riferimento con l'evidenziazione della sintassi dell'editor, nel
tema colori dell'editor attivo; per un file senza scheda la riga viene letta dal disco
in background e inserita un attimo dopo. L'intestazione di ogni file indica la sua
cartella, così due `Main.java` in pacchetti diversi si distinguono, il riepilogo
indica cosa è stato cercato («5 riferimenti a area in 4 file»), e un riferimento
che scrive il simbolo (un'assegnazione, `+=`, `++`) è contrassegnato **(scrittura)**. La
dichiarazione stessa non è elencata, quindi Trova riferimenti su un simbolo inutilizzato dice
che non ce ne sono. Una richiesta che fallisce o scade lo dice invece di «Nessun
riferimento».

**Vai al simbolo nell'area di lavoro** apre una ricerca in tempo reale su ogni simbolo del
progetto, metodi compresi, con i tipi del JDK e delle librerie dopo quelli del progetto,
etichettati con il loro modulo o jar. Dove il server invia le corrispondenze man mano che le
trova (Pyright lo fa), l'elenco si riempie mentre la ricerca è ancora in corso, e la
riga su cui ti sei spostato resta selezionata. Con un server Java in esecuzione,
[Cerca ovunque](/docs/navigation#search-everywhere) elenca anche quelle classi
di libreria, nello stesso ordine. Dove nessun server è in esecuzione, il
[proprio indice dei simboli del progetto](/docs/code-navigation#go-to-symbol-in-project) di Editora risponde alla
stessa domanda.

**Anteprima definizione** mostra la definizione sopra l'editor invece di portartici,
lasciando dove erano la tua posizione, lo scorrimento e il numero di schede; Enter
conferma il salto vero e proprio. **Vai alla definizione in una divisione** mette la definizione in
un nuovo gruppo di editor accanto al codice che vi fa riferimento. Entrambi sono descritti in
[Navigazione nel codice](/docs/code-navigation).

**Anche le definizioni dentro le librerie funzionano.** Una definizione Java che si trova nel
JDK o in una dipendenza viene recuperata dal server e aperta in una scheda in sola lettura
ed evidenziata sulla dichiarazione, non all'inizio del suo Javadoc. Dentro quella
scheda il language server continua a funzionare: Vai alla definizione, hover, Trova riferimenti
(che trova le chiamate del tuo progetto), Vai all'implementazione, alla definizione del tipo e alla
dichiarazione, Anteprima definizione ed entrambe le gerarchie, verso un'altra classe di libreria
o di nuovo nel tuo codice. Anteprima definizione su un membro di libreria mostra il suo
sorgente nella finestra di anteprima invece di aprire una scheda.

**Gerarchia delle chiamate e dei tipi** si aprono in una finestra strumenti **Gerarchia**. La gerarchia delle chiamate
mostra chi chiama il metodo sotto il cursore, o cosa chiama (inverti con
l'interruttore Chiamanti / Chiamati); un membro chiamato più di una volta è una riga con il suo
conteggio, come in `append(String) ×2`. La gerarchia dei tipi mostra i supertipi e i
sottotipi di un tipo, e su un'interfaccia si apre sui sottotipi, le sue implementazioni.
Ogni livello viene recuperato dal server quando lo espandi, e Enter o un
doppio clic salta a qualsiasi voce, anche una del JDK o di una libreria.

**Problema successivo** e **Problema precedente** spostano il cursore al successivo o al
precedente errore del file, ricominciando dalla fine (i suoi avvisi quando non ha errori), e dicono
qual è; **Mostra il problema al cursore** dice il problema sotto il cursore, o il
peggiore sulla sua riga. In un file di log scorrono invece i suoi avvisi ed errori
(vedi [il visualizzatore di log](/docs/log-viewer)). Le mappature CUA e Sublime
li assegnano a F8 e Shift+F8, come VS Code.

## Leggere il codice

| Funzione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Documentazione al passaggio (hover) | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Aiuto firma | `lsp.signatureHelp` | `C-c l s` (anche automatico) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Attiva/disattiva suggerimenti inline | `view.toggleInlayHints` | (palette) | — |
| Attiva/disattiva le code lens | `view.toggleCodeLens` | (palette) | — |

La **documentazione hover** si apre in un popup al cursore. La documentazione lunga, come la
pagina man che bash-language-server mostra per un comando come `ls`, scorre dentro un
popup non più alto di una parte della finestra. **Page Down** e **Page Up** la fanno scorrere
dalla tastiera (e `C-v` / `M-v` nella mappatura Emacs); Escape la chiude. Una
pagina man ottiene tutte le sue 80 colonne.

![Un popup hover sopra discountFor in Shelf.java che mostra la firma Discount com.example.shelf.Pricing.discountFor(Item item), il suo Javadoc e il suo parametro](/screenshots/docs/lsp-hover.png "Documentazione hover: la firma e il Javadoc al cursore.")

L'**aiuto sulla firma** mostra l'elenco degli overload del server quando digiti `(` o `,` in una
chiamata: la firma attiva con il parametro corrente evidenziato, un contatore *n/m*
degli overload e la documentazione della firma (per Java, il Javadoc del metodo,
introdotto dal testo `@param` del parametro corrente). Segue la tua digitazione man mano che
inserisci gli argomenti, resta aperto nelle chiamate su più righe, e ti permette di spostarti
tra gli overload con `lsp.nextSignature` e `lsp.previousSignature`. Si
chiude quando il cursore lascia la chiamata, con Escape o con lo scorrimento. Le chiamate
senza argomenti già completate e i riferimenti a metodo non aprono un popup di firma
inutile.

I **suggerimenti inline** (inlay hints) sono le annotazioni del server con i nomi dei parametri e i tipi dedotti,
disegnate in corsivo grigio nella riga, nella posizione che descrivono. Sono **disattivati
per impostazione predefinita**; attivali nella scheda **Funzioni del language server** di Impostazioni →
Completamento codice o con `Toggle Inlay Hints`. Un suggerimento mantiene lo spazio che il server
chiede, così il tipo di una lambda si legge `String s ->`. Passare sopra un suggerimento mostra ciò che il
server ne dice (rust-analyzer e il server TypeScript spiegano lì un tipo),
e Ctrl-clic (Cmd-clic su macOS) su un suggerimento il cui tipo il server
individua va alla definizione di quel tipo. Un suggerimento che il server può scrivere nel
codice (il `: i32` di rust-analyzer dopo un `let`, le annotazioni di tipo di basedpyright)
lo dice al passaggio del mouse: fai doppio clic e diventa testo, come un solo passo di annullamento. Per
impostazione predefinita un suggerimento con il nome del parametro
compare solo dove l'argomento è un letterale; **LSP: Imposta filtro suggerimenti inline**
(`lsp.setInlayHintMode`) passa da questo ai suggerimenti su tutti gli argomenti. I suggerimenti di tipo non vengono mai filtrati; in Java
mostrano il tipo dedotto di una `var` e dei parametri di una lambda. Gli argomenti
indicati solo da un numero (`List.of(e1: 1, e2: 2)`) non ricevono suggerimenti. Non costano nulla
quando sono disattivati. Non tutti i server li forniscono; Pyright, per esempio, no. Attivare i suggerimenti
inline in un file del genere lo segnala nella barra di stato (*I suggerimenti in linea sono attivi, ma
Pyright non ne fornisce per questo file.*), e **Imposta filtro suggerimenti inline** dice che non c'è
niente da filtrare invece di aprire il suo elenco. Attivare **Vista: Attiva/disattiva
evidenziazione semantica** (`view.toggleSemanticHighlight`) dà lo stesso avviso
quando il server del file non invia token semantici, e il file mantiene i colori della
sua grammatica.

Le **code lens** sono i conteggi di riferimenti e implementazioni del server, disegnati
dopo una dichiarazione (`3 references`, `2 implementations`). Una lens si illumina
sotto il puntatore, e un clic apre ciò che conta. Una lens dei riferimenti apre sempre
la finestra strumenti **Riferimenti** con la prima riga selezionata, anche per un
riferimento singolo e per `0 references`, che mostra l'elenco vuoto. Una
lens delle implementazioni esegue Vai all'implementazione. Quando una dichiarazione ha più
di una lens, un breve elenco chiede quale. Sono **disattivate per impostazione predefinita**,
perché ogni conteggio è una ricerca sul server; attivale in Impostazioni → Completamento
codice («Code lens») o con `view.toggleCodeLens` (**Vista: Attiva/disattiva le code
lens**). Attivarle in un file il cui server non ne fornisce, come un file Python
con Pyright, lo segnala nella barra di stato.

L'**evidenziazione delle occorrenze** non richiede comandi: posa il cursore su un simbolo e
ogni sua occorrenza nel file riceve una leggera velatura, con le scritture (assegnazioni) in una tinta
più calda delle letture. È semantica e non testuale, quindi una `x` locale non
illumina un campo `x` non correlato, e sparisce appena il cursore si sposta.

La **diagnostica** compare come sottolineature ondulate nel testo, nella finestra strumenti **Problemi**
(`M-8`), e come segni sulla minimappa e sulla barra di scorrimento. Un suggerimento (il livello
"style" di ShellCheck, per esempio) è disegnato come una tenue linea punteggiata invece che come una vera
sottolineatura ondulata, il codice che il server segna come inutilizzato, come una variabile che nessuno legge,
è disegnato sbiadito, e una chiamata che il server segna come deprecata è barrata.
Questi segni di inutilizzato e deprecato non sono elencati nella finestra Problemi né
conteggiati dal contatore dei problemi.

![Shelf.java con una sottolineatura ondulata rossa sotto un errore di tipo alla riga 44, un indicatore rosso nel margine, il contatore dei problemi in alto a destra nell'editor che indica 1, e la finestra strumenti Problemi sotto: 1 problema in 1 file, raggruppato sotto Java e Shelf.java](/screenshots/docs/lsp-problems.png "Diagnostica: una sottolineatura ondulata nell'editor, un contatore in alto a destra e la finestra Problemi con l'elenco.")

Il **contatore dei problemi** in alto a destra nell'editor mostra gli errori
e gli avvisi del file, e un conteggio attenuato delle note (informazioni e suggerimenti, come
i consigli di ShellCheck sulle virgolette). La spunta verde significa che il server non ha trovato
alcun problema. Finché il server non ha
controllato il file indica **Analisi…** (per Java, finché il progetto non è stato caricato,
e di nuovo dopo un riavvio), e **Non controllato** quando il progetto del file non è stato
importato. Le sue frecce vanno al problema precedente e successivo in quel
file, note comprese, e un clic sui conteggi mostra o nasconde Problemi. Mentre
la finestra Problemi è aperta, le sue frecce e **Problema successivo** / **Problema
precedente** selezionano lì anche il problema che raggiungono, e il focus resta nell'editor.
Si nasconde quando il riquadro del
codice è più stretto di 520 pixel. Quando il cursore si trova su una riga in cui il
server può **correggere un errore**, una **lampadina** rossa con un `!` compare nel
margine; una ambra segna altre azioni rapide, comprese le correzioni di un avviso.
Fai clic su di essa per l'elenco che mostra **Azioni codice** (`C-c l a` in Emacs, `Ctrl+.` nelle
altre mappature, anche `Alt+Enter` in IntelliJ), per la sua riga.
I refactoring, le azioni sul sorgente e Add Javadoc, che un server offre quasi
ovunque, non accendono la lampadina, e la lampadina sparisce appena modifichi la sua riga. In una
divisione compare solo nella vista in cui stai scrivendo; una scheda a cui torni la
mantiene; e i suoi colori vengono dal tema dell'editor (in Summer Dark, Navy Dark, Fall
Dark e Blacky, il cui colore d'accento è il giallo dei segnalibri, la lampadina delle azioni rapide prende
il colore del testo). Entrambe
si possono disattivare in Impostazioni → Completamento codice → Funzioni del language server.
Il **completamento** confluisce nel
popup del [completamento automatico](/docs/languages#autocomplete), che mantiene ogni riga che il
server invia (`os.` in Python elenca tutti i membri del modulo). Quando il
server non ha risposto dopo 300 ms, come può succedere a Pyright su un file molto grande,
il popup mostra le righe che Editora ha senza di lui, con **In attesa di Pyright…**
(o il nome del server del file) sotto di esse, e la risposta del server le sostituisce
quando arriva. La finestra strumenti **Struttura**
costruisce la sua struttura dai simboli del documento del server, con veri
tipi, icone per tipo e firme dei metodi. Un server che elenca i suoi simboli
in modo piatto, come fa bash-language-server, li vede annidati sotto la funzione che
li contiene, e una variabile assegnata più volte nello stesso ambito è elencata
una volta. In un `pom.xml` la struttura indica ciò che il server XML elenca solo per
elemento: una `dependency`, un `plugin`, una `exclusion` o una `extension` con il suo
`groupId:artifactId`, e un `profile`, una `execution`, un `repository` o un
`pluginRepository` con il suo `id`, così cinque righe "dependency" diventano un elenco in cui puoi
scegliere.

Ogni riga della finestra Problemi termina con il codice della regola quando il server ne fornisce
uno, per esempio `[SC2086]` (ma non con gli id numerici dei problemi di jdtls, che non rimandano
da nessuna parte). Fai clic destro su una riga per **Apri la documentazione della regola**,
che apre la pagina della regola (ShellCheck collega ogni codice al suo wiki), e
**Copia codice**, che mette il codice negli appunti.

Il completamento Java reagisce subito dopo l'accesso a un membro e avvia il completamento
degli identificatori dopo una breve pausa. Il suo popup di documentazione mostra il Javadoc dell'elemento;
i tipi elencati in **Esclusi da import e completamento (Java)** nella scheda Funzioni del language server (l'elenco di vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` e simili, più `java.awt.*` per impostazione predefinita) non vengono
proposti, importati né elencati da Vai al simbolo e Cerca ovunque; i metodi statici di JUnit e Mockito
come `assertEquals` e `mock` vengono proposti senza un import, che
viene poi aggiunto; e in un argomento o in un'assegnazione propone anche una catena di chiamate che
dà il tipo atteso, come `Collectors.toList()` dentro `collect(`. L'elenco
confronta ciò che digiti con il nome, non con l'elenco dei parametri. Enter e Tab accettano l'elemento selezionato senza
inserire anche un ritorno a capo o un'indentazione; gli elenchi di risultati completi filtrano in locale,
e le richieste obsolete vengono annullate mentre continui a digitare. Gli overload restano
distinti, i caratteri di conferma e gli intervalli del server vengono rispettati, e il completamento
dei metodi riusa le parentesi già presenti nel file prima di richiedere l'aiuto sulla
firma. Gli import automatici possono seguire senza problemi la digitazione continuata e restano raggruppati con
il completamento per annulla e ripeti; una risposta che non può più essere ribasata viene
scartata invece di toccare il testo più recente.

Il **completamento per tipo** (Modifica → Completamento per tipo; Ctrl+Shift+Space nelle
mappature IntelliJ) apre l'elenco solo con ciò che corrisponde al tipo che il codice si aspetta
al cursore, e la barra di stato indica quel tipo. Editora legge il tipo da:

- una dichiarazione (`String s = `);
- un'assegnazione, usando il tipo con cui il nome è stato dichiarato;
- `return`, usando il tipo di ritorno del metodo;
- una condizione (`if (`, `while (`, dopo `&&`, `||` o `!`), che si aspetta
  `boolean`;
- l'argomento di una chiamata, usando il parametro che mostra l'aiuto sulla firma, in ogni
  overload che la chiamata potrebbe essere: `System.out.println(` propone un `int` oltre a un
  `char[]`, e la barra di stato indica gli altri tipi.

La variabile di tipo di un metodo generico prende il tipo che la riga dichiara, confrontato
con il tipo di ritorno del metodo: `List<String> l = List.of(` si aspetta una `String`,
e `String[] a = names.toArray(` un `String[]`. Dentro l'argomento di un'altra chiamata
(`names.contains(requireNonNull(`) resta aperta.

L'elenco mantiene i campi, le variabili e i metodi di un tipo adatto, `null` per
un oggetto, e `true` e `false` per un booleano. Dopo `new`, mantiene le
classi che implementano il tipo (`ArrayList` per una `List`). Anche una tua classe
che implementa o estende il tipo atteso resta, perché jdtls la classifica
come corrispondenza. Dove il codice non si aspetta un tipo particolare, si apre l'elenco completo e
la barra di stato lo dice.

I **suggerimenti in linea** (testo fantasma) vengono da un server che li offre, come
il language server di Copilot (LSP 3.18 `textDocument/inlineCompletion`). Dopo una
breve pausa nella digitazione, il suggerimento del server compare in testo attenuato al
cursore; uno che si estende su più righe mostra le altre righe sotto la riga del cursore,
sopra le righe che stanno lì, finché non viene accettato o scartato. Niente di esso è nel
file finché non lo accetti: salvataggio, annullamento e problemi non vengono toccati.

| Azione | Comando | Tasto |
| --- | --- | --- |
| Accetta il suggerimento | — | Tab |
| Scartalo | — | Escape |
| Accetta la sua parola successiva | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Suggerimento successivo / precedente | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Chiedi subito | `edit.inlineCompletion` | Mappature VS Code: Alt+\ |
| Attivali o disattivali | `view.toggleInlineCompletion` | (palette) |

Tab accetta solo mentre un suggerimento è visibile; altrimenti indenta, espande uno
snippet o prende la riga dell'elenco di completamento come prima. Con l'elenco di completamento
aperto, la sua riga viene inviata insieme e l'elenco mantiene Tab e Enter. Il testo che digiti e che
corrisponde al suggerimento lascia visibile il resto; qualsiasi altra cosa lo scarta, e ogni
tasto premuto annulla la richiesta in corso. Un suggerimento accettato sostituisce il testo
che il server dice di riscrivere (una `)` chiusa automaticamente, coperta mentre il testo fantasma
è visibile), si espande come snippet quando lo è, e poi esegue il comando
successivo del server. In modalità Vim compare solo in modalità inserimento. Disattivalo con
**Suggerimenti in linea (testo fantasma) dal server di linguaggio** in Impostazioni → Completamento
codice; mentre un server del file li offre, sostituiscono lì il
[completamento in linea IA](/docs/ai).

La finestra Problemi ha un selettore **File aperti / Intero progetto**
(`lsp.toggleProjectProblems`), più un comando **Compila progetto**
(`lsp.buildWorkspace`) che ricompila il progetto Java e la riempie; dice
quando la build ha trovato errori. Con **File aperti** selezionato, i problemi vengono solo
dai file che hai aperto, quindi un errore di compilazione in un file che non hai toccato non
è elencato. File aperti è l'impostazione predefinita, quindi la finestra elenca di più solo quando lo
chiedi. Con **Intero progetto** selezionato, salvare un file Java esegue una build
incrementale silenziosa, così un errore in un file chiuso sparisce appena la sua causa è corretta.
Con File aperti, la stessa build viene eseguita quando è aperto un altro file del progetto, in
questa finestra o in un'altra sullo stesso progetto, così
un file che chiama un metodo che hai appena rinominato altrove mostra subito l'errore.

Per Python, **Intero progetto** fa controllare a Pyright ogni file Python del
progetto, aperto o no, il che può richiedere un po' su uno grande; **File aperti**
gli fa controllare solo quelli aperti. **Compila progetto** su un file Python porta
Problemi su Intero progetto e lo dice nella barra di stato.

Un language server che riporta l'intero progetto su richiesta (la diagnostica dell'area di lavoro
di LSP, offerta da server come basedpyright, vtsls e Roslyn) riempie
**Intero progetto** allo stesso modo: i file vengono elencati man mano che il server li controlla,
un salvataggio richiede di nuovo ciò che ha cambiato, e **Compila progetto** su uno dei suoi file
glielo richiede da capo. Un file aperto mantiene i problemi che il server fornisce per il suo testo
attuale. Si elencano al massimo 5.000 file con problemi per server.

I problemi del progetto anziché di un file, come una versione del JDK che la build
si aspetta e che la macchina non ha, vengono segnalati dopo che un progetto Maven o Gradle
è stato importato: indicati nella riga di stato, ed elencati in Problemi in entrambi gli
ambiti.
