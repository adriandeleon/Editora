---
title: Java
description: "Il language server Java e i suoi refactoring, i progetti Java e il debug di Java: hot code replace, thread e debug tramite Maven o Gradle."
source: 189317ad4854
---

Java riceve l'intelligenza del codice da Eclipse JDT LS (`jdtls`), esegue dal margine un file sorgente compatto, un programma a file singolo o qualsiasi classe principale, e fa il debug con l'adattatore di debug Java. Ciò che hanno in comune tutti i linguaggi si trova nelle pagine [language server](/docs/lsp), [esecuzione](/docs/run-debug) e [debug](/docs/debugging); questa pagina tratta ciò che è specifico di Java.

## Language server

<a id="the-java-server-and-your-project"></a>

- **Cartelle non attendibili.** In una cartella che non hai reso attendibile, jdtls si avvia
  senza la build Maven o Gradle del progetto, e il file lo segnala con
  **Rendi attendibile**; vedi
  [Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build).
- **Quale jdtls.** L'installazione scarica jdtls **1.63.0**. [Doctor](/docs/doctor)
  indica la versione installata e avvisa quando è più vecchia, con un pulsante
  [Installa aggiornamento…](/docs/doctor#update-for-servers-older-than-editoras)
  che installa la 1.63.0 e riavvia il server su di essa.
- **Quale JDK.** jdtls stesso richiede un Java recente (25 per jdtls 1.63, letto
  dal jdtls installato), e riceve quello che Editora trova anche quando `JAVA_HOME` è
  più vecchio; quando non ce n'è nessuno lo dice, e la riga di jdtls in Doctor indica il Java
  su cui gira e la sua versione. Tra due JDK della stessa versione, un progetto riceve quello
  con i sorgenti, così i nomi dei parametri e la documentazione del JDK vengono mostrati; quando nessun JDK di quella
  versione li ha, Doctor dice quale pacchetto li aggiunge, leggendo il JDK con cui la build
  compila (il `<release>` del plugin del compilatore, un pom padre, una toolchain Gradle
  o un version catalog). Il
  JDK predefinito per i tuoi progetti, su cui gira anche Gradle, è Impostazioni → Strumenti
  di build → JDK predefinito, altrimenti il JDK del `java` nel tuo `PATH`, altrimenti
  `JAVA_HOME`, altrimenti il JDK più recente installato. È il JDK su cui gira un file Java senza
  strumento di build, quindi jdtls compila un file sciolto o una semplice cartella per il
  Java che lo esegue, e una classe del JDK aperta durante il debug mostra il sorgente
  di quel JDK. Un JDK predefinito cambiato raggiunge subito un jdtls in esecuzione; solo il Java
  su cui gira jdtls stesso aspetta **LSP: Riavvia il server…** (o un riavvio di tutti
  i server). I daemon Gradle
  che jdtls avvia per le sue importazioni si fermano dopo 10 minuti di inattività.
- **Sorgenti delle librerie.** Una classe di libreria Maven che apri (con Vai alla definizione,
  per esempio) riceve i suoi sorgenti quando un repository li ha: la scheda mostra il codice vero,
  con i nomi dei parametri e il Javadoc. Una classe che non ne ha viene mostrata
  decompilata, e la sua scheda lo dice con due pulsanti: **Scarica sorgenti** cerca nel
  tuo repository locale e su Maven Central (alla cui ricerca può chiedere tramite il
  checksum del jar), e **Scegli sorgenti…** collega un `-sources.jar` o uno
  zip dal disco, per un jar di `lib/` o un artefatto installato solo in locale. La
  palette li ha entrambi come **LSP: Scarica i sorgenti della libreria**
  (`lsp.downloadLibrarySources`) e **LSP: Scegli i sorgenti della libreria…**
  (`lsp.attachLibrarySources`). I sorgenti di una libreria Gradle vengono dalla sua build,
  e una classe del JDK senza sorgenti è un JDK senza `src.zip` (vedi Quale JDK
  sopra). Una volta che una libreria ha i suoi sorgenti, ogni sua scheda aperta li mostra
  subito. Per scaricare in anticipo i sorgenti di ogni dipendenza, attiva Impostazioni → LSP →
  **Scarica i sorgenti delle librerie quando si importa un progetto Java** (disattivato per impostazione predefinita;
  solo Maven), oppure esegui **Vista: Attiva/disattiva il download dei sorgenti delle librerie all’importazione**
  (`view.toggleJavaDownloadSources`). Si applica alla prossima importazione; **LSP: Pulisci l’area di lavoro
  Java e riavvia** lo applica subito. La prima volta che un progetto Maven viene importato
  con l'opzione disattivata, il suo file Java la propone una volta (il completamento mostra `arg0` per i
  parametri di un metodo di libreria finché i sorgenti non ci sono): **Scarica sorgenti**
  la attiva e importa di nuovo il progetto da capo; **Non ora** la lascia disattivata.
- **Un'importazione non riuscita dice perché.** Quando jdtls non riesce a importare il progetto, la barra
  di stato indica il motivo, ciascuno dei suoi file aperti dice **Non controllato**, e Problemi
  elenca gli errori del file di build stesso. Questo copre una build Gradle che non gira
  (un file settings che fa `include` di una cartella che non esiste, per esempio), un pom che
  non si riesce ad analizzare, e un pom di cui Maven non riesce a costruire un modello: una dipendenza senza
  `<version>`, un padre che non riesce a risolvere. Un errore che appartiene a un solo modulo o
  cartella viene indicato con quel nome, come in **jdtls (app): il progetto non è stato importato**, e
  il resto del progetto continua a essere controllato. Un modulo con
  `<packaging>pom</packaging>` che contiene sorgenti Java dice che Maven non ne compila
  nessuno. Correggi il file di build e salvalo, oppure esegui **Ricarica configurazione del progetto**:
  il progetto viene importato di nuovo, dopo un errore nel modello di un pom con un'area di lavoro ripulita,
  e una correzione che arriva con `git pull` o da un altro editor fa lo stesso. Un progetto
  che si importa con problemi di build (una dipendenza Maven o Gradle che non si
  trova) viene caricato e controllato, e Problemi li elenca. Un file che la build
  esclude di proposito (un progetto di esempio annidato, `buildSrc`, un sorgente escluso)
  non fa sembrare guasto un progetto sano.
- **La cartella del progetto resta pulita.** jdtls tiene i file `.project`,
  `.classpath` e `.settings/` di Eclipse nella propria area di lavoro, non nel tuo progetto.
- **I file di build si sincronizzano al salvataggio.** Una modifica a `pom.xml` o `build.gradle` raggiunge
  il classpath quando la salvi, anche quella di un modulo in una cartella che non hai mai espanso,
  e così una fatta fuori da Editora (un `git pull`, un cambio di ramo).
- **Un server per build.** I file dei moduli di uno stesso reactor Maven o di una stessa build
  Gradle condividono un server anche senza un progetto aperto. Una semplice cartella di file `.java`
  con package, e senza file di build, ottiene la cartella dei sorgenti giusta appena
  si apre un file. I file Java mantengono il loro server fino a 50.000 righe.
- **Lo stile del codice del progetto.** Le impostazioni di importazione di IntelliJ nel
  `.editorconfig` del progetto (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) stabiliscono l'ordine degli import e quando
  gli import diventano `*`. Il profilo del formattatore Eclipse con cui formatta la tua build
  (il `<eclipse><file>` di Spotless o `eclipse().configFile(…)`, altrimenti
  `eclipse-formatter.xml` nella radice del progetto) è quello che usa Formatta documento.
  Modificare il profilo, o rimuoverlo, ha effetto senza riavviare il server,
  anche per un profilo tenuto nella `.settings` di Eclipse o in una cartella `config`, e un
  profilo rimosso mentre Editora era chiuso non formatta più alla vecchia maniera. Un
  progetto che ha già una cartella `.settings` di Eclipse riceve lì le impostazioni del compilatore
  di jdtls (un `org.eclipse.jdt.core.prefs` sotto commit cambia);
  un progetto che non ce l'ha non riceve nulla.
- **Lombok.** Per un progetto la cui build dichiara Lombok, jdtls gira con Lombok come
  suo agente, usando il jar di Lombok più recente già presente nella tua cache locale di Maven o Gradle,
  così i membri che Lombok genera vengono visti. Quando non ne è ancora stato scaricato
  nessuno, Editora propone di scaricare Lombok da Maven Central e riavvia il
  server con esso.
- **Analisi dei null.** In un progetto con le annotazioni null di JSpecify, `javax.annotation`, Spring o
  Eclipse, jdtls controlla l'uso di `@Nullable` e `@NonNull`:
  dereferenziare un `@Nullable`, o restituire null dove è dichiarato
  `@NonNull`. Resta in silenzio sul codice che il progetto non annota da sé: un
  valore dal JDK o da una libreria non è una "unchecked conversion", e
  ridefinire un metodo di libreria non annotato (`Application.start(Stage)`) in un
  package `@NullMarked` non è una "illegal redefinition", come con NullAway.
- **Ripartire da zero.** **LSP: Pulisci l’area di lavoro Java e riavvia**
  (`lsp.cleanJavaWorkspace`) elimina l'indice jdtls del progetto e il
  classpath che aveva ricavato, poi importa di nuovo il progetto: il rimedio per un indice
  obsoleto o corrotto.

![Shelf.java con il cursore su una riga il cui tipo è sbagliato e l'elenco delle azioni di codice aperto al cursore: due righe Correzione, Cambia il tipo di label in double e Cambia il tipo di total in String, poi una riga Assistenza, Aggiungi il modificatore final per label, ciascuna descritta a parole](/screenshots/docs/lsp-code-actions.png "Le azioni di codice aperte al cursore: prima le correzioni, poi l'assistenza e i refactoring.")

### Refactoring Java che fanno una domanda

Tre refactoring del menu Azioni codice hanno bisogno di più della posizione del cursore,
quindi ciascuno chiede prima di agire. Richiedono il language server Java.

**Sposta** dipende da ciò su cui si trova il cursore:

| Su | Lo sposta in |
| --- | --- |
| Una classe | un altro package, scelto da un elenco |
| Una classe annidata | un nuovo file tutto suo, o un'altra classe |
| Un membro statico | un'altra classe |
| Un metodo d'istanza | uno dei suoi parametri o campi |

Spostare una classe elenca i package delle sue cartelle dei sorgenti (per una classe del
codice principale, solo i package principali), e termina con **Nuovo pacchetto…**: scrivi un package che non esiste ancora e la sua cartella
viene creata sotto la cartella dei sorgenti corrente. Uno Sposta metodo d'istanza in cui jdtls
trova problemi li mostra prima e sposta solo se continui.

**Estrai interfaccia** mostra i metodi della classe come un elenco di caselle di controllo, poi chiede
il nome dell'interfaccia e il suo package.

**Cambia firma** presenta la firma del metodo come una riga di testo da
modificare:

```java
public String greet(Helper helper, int n)
```

In quella riga puoi rinominare il metodo, cambiarne la visibilità o il tipo di ritorno,
e riordinare, rinominare, cambiare il tipo o rimuovere parametri. Per **aggiungere** un parametro, scrivilo
come `type name = value`; il valore è ciò che i chiamanti esistenti gli passano:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Una riga che non si può leggere come firma di metodo viene rifiutata e non
cambia nulla. Quando Cambia firma o Sposta modifica altri file, questi vengono elencati
prima, spuntati, come fa una [ridenominazione](/docs/lsp-editing#rename-preview), e un file che togli dalla spunta
resta com'è.

### Assistenze solo per Java

**Il codice incollato si importa da solo.** Incolla un frammento in un file Java e al server
viene chiesto di quali import ha bisogno il testo incollato; vengono aggiunti per te, e solo
per i nomi che il testo incollato usa. Solo il
language server può farlo, perché serve il risolutore dei tipi. Una risposta che
ha perso la gara con la tua digitazione viene scartata invece di essere applicata a un testo per cui non era
stata calcolata. Nella mappatura dei tasti Emacs, uno yank (`C-y`) e ogni `M-y` ricevono gli import
di cui il loro testo ha bisogno, ogni voce del kill ring con il file da cui è stata tagliata, e `M-y`
continua a funzionare dopo che quegli import sono arrivati.

**Incollare in una stringa ne fa l'escape del testo.** Incollato tra le virgolette di una stringa
Java, `C:\temp "x"` diventa `C:\\temp \"x\"`, e le righe incollate diventano
stringhe concatenate, ciascuna che termina con `\n`. Il testo copiato dall'interno di un
letterale stringa si incolla così com'è, già con l'escape. In un text block viene fatto l'escape solo delle barre rovesciate (e di
un `"""`), e in un letterale char della sua barra rovesciata e dell'apice. Un solo Annulla
riprende l'incollaggio.

**Posizionamento intelligente del punto e virgola.** Digitare `;` a metà di un'espressione lo mette
alla fine dell'istruzione: `compute(1, 2|)` diventa `compute(1, 2);|`. Il
punto e virgola non viene mai trattenuto in attesa del server, perché questo farebbe aspettare a ogni
battuta un viaggio di andata e ritorno. Finisce dove l'hai digitato e si sposta dopo
se il server non è d'accordo, come un unico passo di annullamento. Se continui a digitare (il caso
comunissimo di `;` e poi Enter), il documento è andato oltre la risposta, quindi la
correzione viene saltata invece di essere applicata in ritardo.

Entrambe richiedono che il language server Java sia in esecuzione. Gli import del codice incollato sono **attivi per
impostazione predefinita**; il posizionamento intelligente del punto e virgola è **disattivato per impostazione predefinita**. Puoi cambiarli in
Impostazioni → Completamento codice, oppure con `view.togglePasteImports` e
`view.toggleSmartSemicolon`.

**Reindenta durante la digitazione** fa lo stesso su `;`, `}` e Enter. È solo indentazione,
mai una riformattazione della riga sotto di te, e l'auto-indentazione locale agisce
comunque per prima, quindi niente sembra più lento e il server corregge solo i casi che
l'euristica sbaglia. Disattivato per impostazione predefinita: attivalo in Impostazioni → Completamento codice oppure
con `view.toggleOnTypeFormatting`.

**Un Javadoc per la dichiarazione sottostante.** Digitare `/**` sopra un metodo o una classe
chiude il commento e propone il modello **Javadoc comment** del server, con
`@param`, `@return` e `@throws` per quella dichiarazione. Premere invece Enter
divide il commento come al solito.

**Organizzare gli import e formattare al salvataggio.** **Organizza le importazioni al salvataggio (Java)** e
**Formatta al salvataggio (Java)** in Impostazioni → Completamento codice → Funzioni del language
server riordinano un file Java dopo che lo salvi, e lo salvano di nuovo quando questo lo ha
cambiato, come fanno le Actions on Save di IntelliJ. Entrambe sono disattivate per impostazione predefinita. Il salvataggio automatico non
le esegue mai, perché organizzare gli import mentre digiti rimuoverebbe quello che hai
appena aggiunto, e un import ambiguo viene tralasciato invece di chiedere. Mentre
Organizza import ti chiede quale classe importare, un salvataggio non esegue nessuna delle due,
così la tua risposta vale ancora.

**Pulizie.** **Codice → Pulisci file** applica le pulizie di jdtls che spunti
sotto **Pulizie Java → Scegli le pulizie…** nella stessa pagina delle Impostazioni: aggiungere `@Override`
e `@Deprecated`, rimuovere i modificatori ridondanti e le chiamate `super()`, qualificare
i membri, aggiungere `final`, usare `instanceof` con pattern matching, le switch expression,
le lambda, try-with-resources e i text block, e altro ancora (19 in tutto). Le prime
quattro sono attive per impostazione predefinita; le altre riscrivono il codice, quindi sta a te sceglierle.
**Pulisci al salvataggio (Java)** le esegue dopo un salvataggio esplicito, prima di Organizza
import e Formatta.

## Esecuzione

**Esegui file** (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) esegue un file sorgente
compatto, un programma a file singolo (`java File.java`) o uno script shebang
`java --source`. In un progetto Maven o Gradle, ogni `main` riceve un ▶ nel margine e
gira con il classpath del progetto. Funziona anche un'applicazione JavaFX: i suoi jar JavaFX
vanno nel module path con `--add-modules`, come li mette `javafx:run`,
a meno che le opzioni della JVM della configurazione impostino già `--module-path` o
`--add-modules`. Sia Esegui sia Debug lo fanno. Con JavaFX 24 o successivo concede anche
ai moduli JavaFX che caricano codice nativo `--enable-native-access`, così
JDK 24 e successivi non stampano un avviso "restricted method" a ogni esecuzione. Vedi
[Eseguire file](/docs/run-debug#running-files) e
[Eseguire la classe principale di un progetto](/docs/run-debug#running-a-projects-main-class).

## Test

I test JUnit in un progetto Maven o Gradle ricevono un ▶ nel margine su ogni test
e classe di test. **Esegui il test al cursore** (`test.runAtCaret`) esegue il test in cui si trova
il cursore tramite lo strumento di build, e i risultati riempiono Risultati dei test; vedi
[Esecuzione dei test](/docs/test-runner). I test che avviano container con Testcontainers
girano allo stesso modo, purché ci sia Docker o Podman; vedi
[Testcontainers](/docs/test-runner#testcontainers).

![La finestra strumenti Risultati dei test dopo un'esecuzione Maven: 9 test su 9 superati con una barra verde piena e 2,0 s, un campo di filtro, l'albero dei metodi di ShelfTest ciascuno spuntato con il suo tempo, e il riepilogo dell'esecuzione a destra: 9 superati, 0 falliti, 0 saltati](/screenshots/docs/test-results.png "Risultati dei test dopo un'esecuzione dei test con Maven: i conteggi nell'intestazione, ogni test nell'albero.")

## Debug

I sorgenti `.java` compatti e i file shebang Java `--source 25+` senza estensione si possono
sottoporre a debug con breakpoint, esecuzione passo passo e variabili locali. Editora fa corrispondere
breakpoint e frame dello stack al file originale e rimuove i suoi file compilati temporanei
dopo la sessione. Il debug di Java richiede il language server Java
e l'adattatore di debug descritti sotto. In una cartella che non hai
reso [attendibile](/docs/trusted-folders), il language server Java gira
senza la build Maven o Gradle del progetto, quindi rendi attendibile la cartella prima di
fare il debug del codice di un progetto.

Il debug dei test JUnit si fa dalla loro icona nel margine, con *Esegui il debug del test al cursore*, oppure
con Debug nel file di test (vedi [Avviare una sessione Java](#starting-a-java-session)),
compresi i test dentro classi `@Nested`; vedi
[Esecuzione dei test](/docs/test-runner).

### Avviare una sessione Java

**Debug** su un file Java fa il debug del `main` di quel file. Quando il file non ha
`main` e la sua cartella ha una sola classe principale, Debug esegue quella classe, e la
console di debug dice quale programma è in esecuzione. Il Debug ▶ del margine e Debug su un file
usano la [configurazione di esecuzione](/docs/run-debug#run-configurations) salvata che indica la stessa
classe, così valgono i suoi argomenti, le opzioni della JVM, l'ambiente, la cartella di lavoro e il JDK,
come per Esegui ▶. Prima di un avvio Java, Editora salva ogni file Java non salvato
del progetto.

In un file di test JUnit di un progetto Maven o Gradle, Debug fa il debug del test al
cursore, o dell'intera classe quando il cursore è fuori da un test, come fa Esegui il debug
del test. Il cursore sulle annotazioni di un test, come `@Test`, conta come dentro quel
test. Un file con un proprio `main` viene invece avviato come programma.

In un progetto Maven o Gradle, Debug compila prima, così il programma esegue il codice
che vedi. Debug su un file compila il progetto con il language server Java: se
quella compilazione trova errori, non viene avviato nulla, la console di debug elenca
gli errori come link alle loro righe (con percorsi relativi al progetto), la
barra di stato ne indica il numero, e la finestra Debug mostra «Non avviato: la
compilazione non è riuscita». Se il progetto non è stato importato, la console lo dice
invece; quando i suoi errori citano una versione di Java, scegli un altro JDK predefinito in
**Impostazioni → Strumenti di build**. Se la compilazione non può essere eseguita, il programma parte comunque,
e la console ti avvisa quando un file class manca o è più vecchio del suo
sorgente.

*Esegui il debug della classe principale* e Debug su una configurazione salvata compilano con lo strumento
di build quando **Compila prima di Esegui e Debug** è attivo (l'impostazione predefinita): Maven `compile`,
o `test-compile` per una classe sotto `src/test`; Gradle `compileJava` o
`compileTestJava`. La compilazione gira nella console di debug, tramite lo stesso Maven
o Gradle usato dall'albero delle attività, e una compilazione non riuscita interrompe l'avvio. Con
l'impostazione disattivata, compilano con il language server Java, come fa Debug su un file.
In un progetto Gradle il language server Java compila anche dopo Gradle,
perché il programma gira dai file class che scrive, così il programma esegue il codice
che hai modificato. Il daemon Gradle avviato da questa compilazione si ferma dopo 10 minuti
senza lavoro. Interrompi durante una delle due compilazioni annulla l'avvio. Una configurazione di esecuzione
con un [passo prima dell'avvio](/docs/run-debug#a-step-before-the-launch) usa invece quel passo come
compilazione. Il passo di una configurazione Java gira nella radice del progetto, qualunque sia la
cartella di lavoro della configurazione.

Anche una classe con una riga `package` in una cartella senza `pom.xml` né build Gradle
può essere sottoposta a debug, e una classe del genere ha **Debug del file** nel menu
contestuale dell'editor. In una finestra di progetto per una cartella del genere, *Esegui il debug della classe principale* e
Debug su una configurazione Java salvata funzionano, e il programma gira nella radice del
progetto.

Un file `.java` sciolto, o una cartella di progetto senza Maven o Gradle, viene compilato
dal language server Java prima di ogni Debug, così il programma esegue sempre il
codice che hai salvato. Quando quella compilazione segnala errori o non può essere eseguita (una cartella con
diversi package può essere più di quanto il language server ricostruisce senza uno
strumento di build), Editora compila il file con `javac` dalla radice dei sorgenti indicata dalla sua
riga `package`. `javac` compila solo il codice che il programma usa, quindi solo
gli errori lì bloccano l'avvio, elencati nella console di debug come in un progetto
Maven; un file guasto che il programma non usa mai, o un test JUnit senza JUnit,
no. Il codice che non compila non viene mai eseguito. Il passo prima dell'avvio di una configurazione
gira per primo, e la compilazione dopo. Il programma gira sul
JDK predefinito, altrimenti sul `java` del tuo `PATH` (vedi
[Con quale runtime gira un programma](/docs/run-debug#which-runtime-a-program-runs-under)).
Quando la cartella del JDK predefinito non esiste più, la console di debug lo dice e
il `java` del tuo `PATH` esegue il programma. Un file sorgente compatto viene sempre
compilato da `javac`.

Mentre il language server compila prima di un avvio, la finestra Debug mostra
*Compilazione…* dal momento in cui premi Debug, e Interrompi annulla l'avvio.

**Avvia / Continua** (e il ▶ verde della finestra Debug), **Debug del file** nel
menu contestuale dell'editor e Esegui il debug del test fanno un controllo prima di avviare.
Avvia / Continua su una sessione in pausa la fa continuare. Per un altro file, una sessione
in pausa, in esecuzione o ancora in avvio (in compilazione, in attesa che un
test parta, o in attesa che tu scelga una classe principale) viene sostituita solo
dopo che hai acconsentito, per esempio a *Main.java è in pausa nel debugger. Fermarlo
e fare invece il debug di App.java?* Per lo stesso file, la barra di stato dice che è
già sotto debug e se è in esecuzione, in pausa o ancora in avvio. Esc
sul selettore della classe principale annulla l'avvio.

**Debug: Collega a un programma in esecuzione…** (`debug.attach`) su un file Java si collega
a una JVM in ascolto per un debugger. La prima volta in un progetto, chiede
`host:port`, proponendo `localhost:5005`. Dopo, elenca gli indirizzi a cui questo
progetto si è collegato, al massimo otto e i più recenti per primi, poi **Altro
indirizzo…**, che ne chiede uno proponendo il più recente, e per ultimo
**Un programma di questa macchina…**, che apre
[Collega a un processo](/docs/debugging-sessions#attach-to-process). L'elenco viene conservato
con il progetto, quindi c'è ancora dopo un riavvio. Quando all'indirizzo non ascolta nulla,
la console di debug mostra l'opzione `-agentlib:jdwp` che avvia una JVM
in ascolto su di esso.

**Debug: Ricollega** (`debug.reattach`, `C-c C-d S-a`) si collega di nuovo
all'ultimo indirizzo a cui questo progetto si è collegato, senza chiedere. Prima del primo collegamento,
la barra di stato dice di usare Collega a un programma in esecuzione. Ricollega si trova in
**Esegui ▸ Avvia e collega**.

Quando il debug di Java non riesce a partire, la barra di stato indica il pezzo
mancante: LSP è disattivato, il language server Java è disattivato, oppure jdtls o
java-debug non sono stati trovati. La scheda Java di **Impostazioni → Debug** ha un
pulsante **Installa…** per ciò che manca.

### Eseguire passo passo il codice Java

Entra salta le classi del JDK (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
e poche altre) e i metodi sintetici, e le variabili di un frame comprendono i campi statici
della sua classe. Puoi disattivare entrambe le cose nella scheda Java di
**Impostazioni → Debug**: **Entra salta le classi del JDK e i metodi sintetici**
e **Mostra i campi statici in Variabili**. Per far saltare a Entra anche le tue classi o
quelle di una libreria, aggiungile a [Non entrare](/docs/debugging-values#dont-step-into).

Quando entri comunque nel codice del JDK o di una libreria, o fai clic su un frame del genere nello
stack delle chiamate, il suo sorgente si apre in una scheda di sola lettura. Una fermata a un breakpoint, una
Pausa o un'eccezione selezionano comunque il frame più vicino del tuo codice.

**Debug: Entra in modo mirato…** (`C-c C-d s`, anche in Esegui ▸ Passo passo) elenca le
chiamate della riga corrente nell'ordine in cui vengono eseguite, per esempio `twice(1)`,
`twice(2)` e `add(twice(1), twice(2))`. Scegline una per entrarci. Su una riga
con una sola chiamata entra direttamente. L'elenco si chiude quando il programma riprende
a girare.

**Debug: Riavvia il frame** (`C-c C-d f`, il menu contestuale dello stack delle chiamate, oppure
Esegui ▸ Passo passo) esegue di nuovo il metodo del frame selezionato dalla sua prima riga
e si mette in pausa lì. È disattivato sul frame più in basso.

Se la connessione al debugger si interrompe, Editora termina subito il programma e
lo dice nella console di debug e nella barra di stato.

![Shelf.java in pausa alla riga 52 in checkout, con total, subtotal e item.name() fissati alla riga 54, la graffa di chiusura del ciclo, che mostra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", e sotto la finestra Debug con lo stack delle chiamate e Variabili](/screenshots/docs/debug-pinned-values.png "Tre valori fissati a una riga, valutati alla fermata.")

### I thread in un programma Java

**Pausa** ferma l'intero programma Java: ogni thread viene sospeso, non solo
quello sullo schermo. **Continua** dopo una Pausa riprende ogni thread. Un passo tra
i due esegue solo il thread su cui fai il passo, e il Continua successivo li riprende comunque
tutti.

Per impostazione predefinita, un breakpoint, un'eccezione o un passo fermano solo il thread che
li ha incontrati, e gli altri thread del programma continuano a girare. Per fermarli tutti, attiva
**Sospendi tutti i thread quando uno si ferma** nella scheda Java di **Impostazioni →
Debug** (disattivato per impostazione predefinita). Continua riprende allora ogni thread. L'impostazione
ha effetto dalla sessione di debug successiva.

Per mettere in pausa o riprendere un solo thread lasciando gli altri come sono, usa la
[vista Thread](/docs/debugging-threads#threads-view).

### Modificare durante una sessione

Il programma in esecuzione mantiene il codice con cui è stato avviato. Quando modifichi un file
durante una sessione, Editora fa corrispondere i breakpoint e la riga di fermata al codice
che il programma esegue, così restano sulle righe giuste. A una fermata in un file modificato,
la barra di stato dice che il programma esegue ancora il codice con cui è partito. Un
breakpoint su una riga che modifichi sul posto, reindenti o racchiudi in un blocco (come
un `if`) continua a funzionare e a fermarsi lì; quando dividi una riga in due, il
breakpoint resta sulla sua prima metà. Un breakpoint su una riga che hai aggiunto durante
la sessione viene mantenuto, e il suo hover dice che avrà effetto nella sessione
successiva. Per eseguire il nuovo codice, riavvia la sessione, oppure lascia che
l'[hot code replace](#hot-code-replace) carichi una modifica al corpo di un metodo.

### Hot code replace

Durante una sessione Java, salvare un file `.java` carica la modifica nel programma
in esecuzione senza riavviarlo. Editora compila il progetto con il language server
Java e invia le classi cambiate al programma. La console di debug
e la barra di stato dicono quali classi sono state sostituite, o perché non lo è stata
nessuna:

- il progetto ha errori di compilazione: correggili e salva di nuovo;
- il programma ha rifiutato la modifica, con il suo motivo. Una modifica al corpo di un metodo
  si può caricare; una modifica come aggiungere o rimuovere un metodo o un campo richiede
  un riavvio, e la console te lo dice;
- per un file senza Maven o Gradle, il programma usa un Java più vecchio di quello per cui il
  codice è stato compilato («il programma usa Java N, ma il codice è stato compilato per
  Java M»): scegli il JDK del programma come JDK predefinito in **Impostazioni → Strumenti
  di build**, oppure riavvia la sessione;
- il language server Java non è riuscito a compilare il progetto;
- la sessione esegue classi compilate con `javac`, perché il language server Java
  non riesce a compilare la cartella: riavvia la sessione per eseguire le tue modifiche;
- il programma esegue già questo codice.

Viene applicata anche una modifica a un metodo che è in esecuzione quando salvi. Quel metodo
continua con il vecchio codice finché non ritorna, e il suo frame nello stack delle chiamate
mostra «old code (replaced while it ran)». Per eseguirlo di nuovo con il nuovo codice,
seleziona il suo frame e usa **Debug: Riavvia il frame**. Il primo metodo di un
thread, come `main`, non ha un chiamante che lo esegua di nuovo, quindi mantiene il vecchio codice
finché il programma non viene riavviato, e la console lo dice.

Scegli quando succede con **Applica le modifiche al codice a un programma Java in esecuzione**
nella scheda Java di **Impostazioni → Debug**:

| Scelta | Cosa fa un salvataggio |
| --- | --- |
| **Al salvataggio** (predefinito) | carica la modifica quando salvi tu un file; il salvataggio automatico no |
| **Solo con «Debug: Applica le modifiche al codice»** | mostra un suggerimento nella barra di stato; esegui **Debug: Applica le modifiche al codice** (`C-c C-d h`, Esegui ▸ Debugger) per caricare le modifiche salvate |
| **Mai** | niente; Debug: Applica le modifiche al codice dice che è disattivato |

Debug: Applica le modifiche al codice carica solo ciò che è salvato. Quando la scheda Java attiva
ha modifiche non salvate, la console lo dice.

L'hot code replace funziona anche in una sessione collegata e nelle sessioni di Esegui il debug del test e di Debug
tramite strumento di build. Lì il programma esegue le classi compilate dal tuo strumento di build,
quindi può essere rifiutata una modifica che una sessione avviata da Editora
accetterebbe; la console ti dice allora di riavviare.

## Debug tramite lo strumento di build

Alcune applicazioni sono fatte per essere avviate dallo strumento di build e non da un semplice
comando `java`. **Debug: Debug tramite strumento di build** (`debug.viaBuild`) avvia
l'app sotto una JVM sospesa tramite Gradle (`run` o `bootRun`) oppure, per un progetto
Maven Spring Boot, `spring-boot:run` con un agente JDWP. Editora
osserva l'output della build in cerca del banner JDWP e collega il debugger quando
l'app è in ascolto. Integra *Esegui il debug della classe principale*, che usa il language
server; un semplice `main` Maven non ha un meccanismo uniforme di debug tramite lo strumento di build, quindi lì usa
*Esegui il debug della classe principale*. Due casi vengono segnalati nella barra di stato: un
`spring-boot-maven-plugin` la cui configurazione imposta i propri `<jvmArguments>`
sostituisce l'agente di debug che Editora passa, quindi l'avvio avvisa in anticipo, e una
build ancora in esecuzione dopo 45 secondi senza banner dice che l'app potrebbe essere
partita senza l'agente e rimanda a *Esegui il debug della classe principale* o alla
configurazione del plugin.

Per [Esegui il debug del test](/docs/test-runner) e Debug tramite strumento di build, in
Maven e in Gradle, ogni JVM avviata dalla build ascolta su una porta libera, così una
porta 5005 occupata non dà fastidio. Gradle e `spring-boot:run` stampano il
banner JDWP, che Editora legge per ricavare la porta. Una JVM di test Maven è diversa:
Surefire 3 stampa quel banner solo dopo che il test è stato eseguito, quindi Editora sceglie
la porta da sé, la passa in `-Dmaven.surefire.debug` e si collega appena
il fork è in ascolto; l'unica riga «Debugger failed to attach: handshake failed»
che la JVM stampa è il controllo della porta di Editora, non un errore. Per Gradle, Editora
passa uno script di inizializzazione che aggiunge l'agente di debug
al task `test`, `run` o `bootRun`. Una build Gradle che gira su un'altra
macchina usa invece `--debug-jvm` e la sua porta fissa 5005. Quando un'esecuzione avvia
diverse JVM, per esempio JVM di test in fork, Editora si collega a ciascuna a turno,
man mano che la sessione precedente termina. **Interrompi** su
una sessione del genere termina anche l'esecuzione di test o di build che ha avviato la JVM, insieme alle
JVM ancora in attesa.
