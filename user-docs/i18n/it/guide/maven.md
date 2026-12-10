---
title: Maven
description: "La finestra strumenti Maven: cosa legge l'albero, profili, moduli, ogni obiettivo dei plugin, il menu Build e la console Output, i nuovi progetti Maven e l'aggiornamento delle versioni."
source: 44eb6b318416
---

Parte di [Strumenti di build](/docs/build-tools).

![La finestra strumenti Maven accanto a un pom.xml aperto: una barra degli strumenti, la radice della build contrassegnata come Attendibile, un campo di ricerca, le fasi del Ciclo di vita da clean a deploy e i profili del progetto](/screenshots/docs/maven.png "La finestra strumenti Maven elenca le fasi del ciclo di vita e i profili dichiarati dal pom.")

## Cosa legge l'albero

L'albero è costruito dal `pom.xml` più vicino **unito alla catena di `<parent>`
che si trova accanto a esso sul disco**, seguita tramite `<relativePath>` (il
valore predefinito di Maven è `../pom.xml`) finché il file è dentro il progetto aperto e le sue
coordinate sono quelle indicate dal figlio. Nella consueta struttura multimodulo i
profili, i plugin e il `<pluginManagement>` sono dichiarati una sola volta nel padre, quindi
l'albero di un modulo porta con sé i profili e i plugin del padre, una voce di
`pluginManagement` riceve un gruppo di obiettivi intitolato *(gestito)*, e una versione di plugin
scritta come `${property}` viene risolta tramite le proprietà unite, così
l'elenco degli obiettivi viene letto dalla versione che la build esegue. Non è un
pom effettivo: nulla viene letto da un repository, e un padre che non è sul
disco all'interno del progetto non contribuisce nulla.

Un'esecuzione associata con un proprio id viene eseguita come `prefix:goal@id`, quindi un plugin
associato due volte esegue l'esecuzione che hai scelto, non entrambe. Un pom che non si riesce ad analizzare
mantiene la sezione **Ciclo di vita**, così `clean` o `compile` si eseguono comunque, e mostra
l'errore di analisi sotto l'albero con un link **Apri pom.xml**. **Esegui** nella
mini barra degli strumenti è disattivato finché non si seleziona una riga di attività e mentre è in corso una build.
In [modalità UI semplice](/docs/workspace-layout#focus-modes) gli strumenti di build sono disattivati, e
un comando di build lo segnala.

## Profili

Ogni `<profile>` è un interruttore **a tre stati**. Il primo clic lo attiva
(`-Pid`); il secondo lo disattiva anche se Maven lo attiverebbe da solo
(`-P!id`); il terzo lo lascia come dice il pom. La riga di un profilo indica perché Maven
lo attiverebbe senza `-P`: *attivo a meno che lo sia un altro profilo*
(`activeByDefault`), oppure la sua condizione `<activation>` (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Un profilo che il tuo
`~/.m2/settings.xml` elenca sotto `<activeProfiles>` appare selezionato e
bloccato: è attivo qualunque cosa dica la riga di comando. L'albero e il popup
*Mostra azioni* condividono un unico insieme di profili selezionati per ogni radice della build, e
ogni attività di quella radice li porta con sé.

## Progetti sotto la radice

Un progetto i cui file di build si trovano una o due cartelle sotto la radice (una sottocartella
`java/`, un repository che contiene diverse piccole build) li elenca in una sezione
**Progetti** in cima all'albero. Sceglierne uno lo rende la radice della build
finché non passi a un file di un altro; quello attuale è contrassegnato
*(corrente)*. Il rilevamento non sale mai sopra la cartella che hai aperto, quindi un progetto
aperto dentro un modulo non esegue mai la build del pom sopra di esso.

## Ogni obiettivo offerto da un plugin

Una lettura letterale di `pom.xml` può mostrare solo un obiettivo scritto dentro un
`<execution>` esplicito. Un plugin dichiarato per l'**invocazione diretta**, come
javafx-maven-plugin, spring-boot-maven-plugin o exec-maven-plugin, contiene solo
`<configuration>` e nessuna esecuzione, quindi quella lettura non gli dà alcuna riga, e
`javafx:run` sarebbe raggiungibile solo digitandolo in *Esegui personalizzato…*.

Per questo ogni plugin riceve una **sezione compressa che elenca ogni obiettivo che offre**,
letta dal descrittore del plugin stesso, con la descrizione di ciascun obiettivo (senza il
markup Javadoc) come suggerimento. Poiché gli obiettivi vengono dal
descrittore e non da una tabella interna di obiettivi noti, la sezione
copre qualunque plugin ci sia nel tuo pom. Il suggerimento del gruppo indica la versione
letta; quando il pom non fissa una versione che Editora possa leggere, dice che gli obiettivi sono
quelli della versione installata più recente e che la build potrebbe usarne un'altra.

La sezione piatta *Plugin* e questi gruppi per plugin si sovrappongono di proposito e
rispondono a domande diverse: quella piatta è *cosa esegue questa build* (con la
fase e l'id dell'esecuzione nel suggerimento), un gruppo è *cosa può eseguire questo plugin*.

Legge **solo il tuo repository locale, mai la rete**, quindi aprire un progetto
non scarica mai nulla e un plugin che non hai scaricato non contribuisce
nulla. I risultati sono memorizzati nella cache, perché il rilevamento viene ripetuto a ogni salvataggio e cambio
di scheda. Un obiettivo di un plugin dichiarato solo dentro un profilo non viene
elencato, anche quando quel profilo è selezionato.

## Eseguire la build di un modulo dalla radice del suo reactor

In un progetto multimodulo, la finestra strumenti Maven di un modulo inizia con una
sezione **Reactor** che contiene un interruttore, *Compila da \<root\> (-pl \<module\> -am)*.
Quando è attivo, ogni attività viene eseguita dalla radice del reactor come
`mvn -f <root>/pom.xml -pl <module> -am <task>`, quindi `compile` o `test` in un
modulo che dipende da un modulo fratello compila anche il fratello, invece di fallire con
"Could not find artifact" finché il fratello non è installato. L'interruttore è offerto solo quando il pom radice
elenca il modulo e la radice è dentro il progetto aperto; un progetto di primo livello
non ha la sezione Reactor.

## Esegui personalizzato… e Ripeti ultima esecuzione

**Esegui personalizzato…** (`maven.runCustom`) accetta una stringa di obiettivi libera. Il campo
parte dall'ultima stringa che hai eseguito, le virgolette raggruppano un argomento (`"a b"` è
uno solo), e indica quali interruttori selezionati (profili, l'opzione del reactor) *non*
aggiungerà, così li digiti quando li vuoi. Ogni progetto conserva una
**cronologia** delle stringhe eseguite, mostrate come righe **Recenti** in cima al
popup *Mostra azioni*. **Ripeti ultima esecuzione** (`maven.rerunLast`) ripete l'ultima
invocazione con la stessa radice, attività e interruttori, e la riga di stato indica
la cartella in cui viene eseguita quando non è quella del file attivo.

## Il menu Build e i tasti

Il sottomenu **Esegui ▸ Build** contiene *Mostra azioni*, *Esegui obiettivo personalizzato…*,
*Ripeti ultima esecuzione*, *Interrompi Maven* e *Aggiorna pom.xml*, poi le finestre strumenti Maven e
Output, così si possono raggiungere dal menu oltre che dalla striscia e dalla
palette.
**Ripeti ultima esecuzione** non ha un tasto predefinito in nessuna mappatura dei tasti. La mappatura IntelliJ associa la
finestra Output a `Alt+Shift+B` (`⌥⇧B`), come fa IntelliJ IDEA; le altre
mappature non associano nulla per impostazione predefinita, e qualsiasi comando `maven.*` può essere associato
in [Mappe dei tasti e scorciatoie](/docs/keymaps).

## La console Output

La scheda Maven della console Output colora le righe `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` e `BUILD FAILURE` con qualsiasi tema dell'editor (e, in qualsiasi scheda, il timestamp,
il livello, il thread, il logger, le eccezioni e i frame dello stack di una riga di log), e una
posizione del compilatore come `App.java:[5,18]` è un link che apre il file a quella riga
e colonna, come già accadeva per le righe di stack trace. La sua intestazione ha quattro controlli
accanto ad Arresta e Pulisci:

- **Trova** (la lente, o la combinazione Trova dell'editor mentre la console ha
  il focus) apre una barra di ricerca sopra l'output. Ogni corrispondenza viene evidenziata finché la
  barra è aperta, quella attuale più marcata, e anche l'output che arriva nel frattempo
  viene evidenziato e contato.
- **Filtra** (l'imbuto, o *Output: Filtra*, `buildOutput.filter`) mostra solo
  le righe di un livello e superiori, o che corrispondono a uno schema, come il
  [visualizzatore di log](/docs/log-viewer) filtra un log. Uno stack trace resta con la sua
  riga ERROR, e il nuovo output viene filtrato man mano che arriva.
- **Esecuzione precedente** conserva l'esecuzione prima di questa dietro un interruttore, così un errore
  si può confrontare con la build precedente senza rieseguirla; Pulisci la scarta.
  Anche i pulsanti dell'intestazione sono comandi: *Output: Svuota l’output*
  (`buildOutput.clear`), *Output: Mostra l'esecuzione precedente* (`buildOutput.previousRun`)
  e *Output: Ferma il lavoro dell’output* (`buildOutput.stop`).
- **Salva output…** scrive la console in un file (viene proposto `maven-output.txt`).
- **Arresta** termina la build, e l'intestazione della console, la barra di stato e Risultati dei
  test mostrano poi **Arrestato**, non un codice di uscita o "Esecuzione non riuscita".

Avviare un'attività mentre un'altra è in corso chiede **Interrompi ed esegui**: la nuova attività parte
quando la build interrotta è terminata. La console conserva gli ultimi 200.000
caratteri e indica in cima quando ha scartato l'output più vecchio.

## Il sottomenu Maven

Un sottomenu **Maven** compare ovunque ci sia un pom a portata di mano: su un `pom.xml` nel
menu contestuale dell'editor, e su una cartella o una riga `pom.xml` nell'albero
Progetto. Contiene **Aggiorna versioni di dipendenze e plugin…**, **Mostra azioni** ed **Esegui obiettivo personalizzato…**, e
ciascuna voce agisce sul pom su cui è stato aperto: fai clic destro su `moduleB/pom.xml` (o sulla sua
cartella) e le voci leggono, elencano ed eseguono quel modulo, non quello in cui si trova la scheda
attiva dell'editor. Quando quella cartella non è quella della scheda attiva, la riga di stato la indica.
*Ripeti ultima esecuzione* e *Interrompi* valgono per tutta la finestra, quindi non sono nel sottomenu; la
palette e la finestra strumenti li mantengono. Dentro il sottomenu le voci perdono
il prefisso "Maven:", perché il sottomenu lo dice già.

Un unico costruttore serve tutte e tre le superfici, quindi offrono sempre le stesse azioni.
Non offre nulla quando Maven è disattivato, quando non c'è un pom sopra la cartella, o su
un file che non è esso stesso un `pom.xml`.

## Nuovo progetto Maven

**Maven: Nuovo progetto Maven…** (`maven.newProject`) crea un progetto da un
archetipo e lo apre in una finestra dedicata. Si trova nel menu File (**Nuovo progetto ▸
Nuovo progetto Maven…**), nel sottomenu **Nuovo ▸** dell'albero Progetto su una cartella, e nella palette, dove
**Maven: Nuovo progetto Maven nella cartella…** (`maven.newProjectHere`) chiede prima la cartella
genitore. Usa il tuo Maven (il comando personalizzato, altrimenti `mvn` nel tuo
`PATH`), mai un wrapper trovato nella cartella di destinazione, e lo segnala prima che la
procedura guidata si apra quando non ce n'è nessuno. Quel Maven gira sul **JDK predefinito** scelto
in Strumenti di build, e durante la generazione la finestra Output si apre su una scheda **Nuovo
progetto** e un'attività in background compare nella barra di stato.

Il selettore di archetipi parte da un **elenco curato di otto** archetipi che generano e
compilano su un JDK attuale: `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` e `-plugin` (1.5) di Apache, `javafx-archetype-simple` e
`javafx-archetype-fxml` di OpenJFX, e `camel-archetype-java` di Apache Camel. Sotto di essi,
**Archetipo personalizzato…** accetta un `groupId:artifactId:version`, e **Carica il catalogo
completo…** scarica il catalogo di Maven Central. Quel file pesa circa 18 MB ed elenca
ogni versione pubblicata di ogni archetipo; Editora lo legge in streaming ricavandone una riga per
archetipo alla sua versione più recente (circa 3.800 righe) e memorizza il risultato in
`~/.editora/cache/archetype-catalog.json` per un giorno, dopodiché il caricamento successivo
chiede a Central se il file è cambiato prima di scaricarlo di nuovo. Uno scaricamento che
fallisce ripiega sulle righe in cache, o sull'elenco curato, mostrando l'errore.
Ogni riga si legge `groupId:artifactId:version — description`, la digitazione
filtra su entrambi, e dove il catalogo elenca un archetipo curato vince la versione
fissata dell'elenco curato. Un archetipo curato viene eseguito subito; uno che hai digitato o caricato è
codice di terze parti, quindi la procedura guidata chiede conferma prima che Maven lo scarichi e lo esegua. La
domanda indica il repository dell'archetipo; **Genera** lo consente una volta,
**Fidati e genera** salta inoltre la domanda per quell'archetipo finché
Editora non viene chiuso, e **Annulla** torna al modulo mantenendo i campi compilati.
**Maven: Imposta URL del catalogo archetipi…** (`maven.setArchetypeCatalogUrl`) fa puntare
*Carica il catalogo completo…* altrove (solo `https`).

Il modulo chiede poi il nome, il percorso e le coordinate. Il package è
ricavato dal group id e dall'artifact id in minuscolo, come fa IntelliJ
(`my-app` diventa `my_app`). La riga di stato sotto il modulo indica quale campo
blocca ancora **Crea**, e quando il modulo è completo dice *Verrà creato
\<folder\>*, con un percorso relativo o con `~` risolto nella cartella che indica.
La cartella può esistere se è vuota; una cartella che contiene file viene rifiutata. Una
sezione compressa **Avanzate** accetta l'`<url>` del progetto, la release Java
(per l'archetipo quickstart viene passata come `javaCompilerVersion` dell'archetipo
stesso) e l'opzione **Aggiorna dipendenze e plugin alle versioni più
recenti** descritta più sotto. Quando l'archetipo è nel tuo repository
locale, una sezione **Proprietà dell'archetipo** elenca le proprietà che
l'archetipo dichiara (una versione di JavaFX o di JUnit, per esempio) con i loro valori predefiniti; un
valore che lasci vuoto mantiene ciò che scrive l'archetipo.

Il `pom.xml` generato si apre nella finestra del nuovo progetto, e il progetto
riceve una configurazione di esecuzione per la sua classe principale il cui
[passo prima dell'avvio](/docs/run-debug#a-step-before-the-launch) è
`maven:compile` e la cui directory di lavoro è vuota (la radice del progetto), così
la prima esecuzione compila prima di avviare. Un archetipo JavaFX non riceve una configurazione di
esecuzione, perché la sua classe principale non si può avviare come semplice programma
con classpath; la riga di stato dice di eseguirlo con `javafx:run`. Un progetto generato
dentro un aggregatore aperto viene aggiunto ai `<modules>` di quell'aggregatore e resta un
suo modulo, invece di aprirsi come secondo progetto.

## Aggiornare le versioni in un progetto esistente

**`maven.updateVersions`** confronta le dipendenze e i
plugin del `pom.xml` più vicino con Maven Central e **mostra cosa cambierebbe prima di scrivere
qualsiasi cosa**. Le ricerche girano in parallelo come attività in background; si fermano al
primo errore di connessione (*Impossibile raggiungere Maven Central.*), e
rieseguire il comando mentre un controllo è in corso annulla il primo. La
finestra di dialogo mostra una **casella di controllo per riga**, attuale → più recente, raggruppate sotto
**Dipendenze**, **Import BOM**, **Plugin**, **Parent** e **Proprietà**;
un salto del numero iniziale (JUnit 5 → 6) porta un'etichetta **major**, e un import di BOM
ha un proprio gruppo perché il suo aggiornamento cambia la versione di tutto ciò che gestisce.
Deseleziona le righe che non vuoi, o rifiuta l'intera finestra. Nulla viene
scritto finché non accetti.

L'aggiornamento viene applicato **tramite il buffer aperto come un'unica modifica**, quindi un solo
`C-z` lo annulla per intero e il buffer resta modificato perché tu lo salvi.
Solo un pom che non è aperto viene scritto su disco.

Ha tre limiti:

- Il marcatore `<release>` di Maven Central **non è considerato affidabile**. Significa "la più recente
  non snapshot pubblicata", che per `maven-surefire-plugin` è stata una milestone per
  anni; l'elenco completo delle versioni viene invece filtrato per stabilità.
- Una versione **non viene mai portata indietro**, cosa che un'impostazione all'ultima versione senza controlli
  farebbe a un pom fissato di proposito. Le versioni sono ordinate secondo le regole di Maven
  stesso (un porting del suo `ComparableVersion`), non come semver, quindi un numero batte un
  qualificatore e `guava 33.0.0-jre` non viene mai "aggiornato" a `r09`; anche un candidato il cui
  numero iniziale è inferiore a quello attuale non viene mai proposto.
- Una **versione guidata da una proprietà** (`${junit.version}`) non viene mai riscritta sul
  posto, e nemmeno un intervallo (`[2.0,3.0)`) o `LATEST` / `RELEASE`. Quando la
  proprietà è dichiarata in questo pom e referenziata **solo da elementi
  `<version>`**, la finestra di dialogo propone la proprietà stessa sotto **Proprietà**, così
  il modo moderno di fissare le versioni è coperto. Una proprietà usata anche altrove (una
  configurazione di plugin, un filtro delle risorse) viene lasciata stare, così come un nome che le
  `<properties>` del pom stesso non dichiarano, come `${project.version}`.

Il piè di pagina della finestra conta ciò che non è stato controllato e perché: *3 versioni non sono state
controllate: 2 da proprietà, 1 ereditata*. Una dipendenza o un plugin senza un
proprio `<version>` è *ereditato*: la sua versione viene da un padre o da un
BOM, e scriverne una cambierebbe il modo in cui viene risolta. In un modulo, la finestra
propone la **versione del padre** come riga e un pulsante **Controlla il pom.xml padre**
che esegue lo stesso controllo sul padre trovato tramite `<relativePath>`.
Un pom che non fissa nulla di proprio lo dice con gli stessi due conteggi. Ogni
artefatto viene risolto indipendentemente, quindi una coordinata assente da Central
lascia stare quella versione invece di far fallire il resto.

La stessa opzione è proposta fin dall'inizio quando
[generi un nuovo progetto](#new-maven-project): l'opzione **Aggiorna
dipendenze e plugin alle versioni più recenti** della procedura guidata risolve entrambi tramite questo
stesso percorso su Maven Central e lo stesso filtro di stabilità, così un progetto appena creato non
parte mai da una milestone o da una beta, e lo stato riporta entrambi i conteggi (*Versioni
aggiornate: 3 dipendenze, 2 plugin*).
