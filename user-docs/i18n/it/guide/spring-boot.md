---
title: Spring Boot
description: "Completamento, hover e controlli per application.properties e application.yml di un progetto Spring Boot, e per i suoi bean e le sue mappature delle richieste nei file Java, dal language server di Spring stesso."
source: f6dbe4fcd349
---

In un progetto Spring Boot, `application.properties` e `application.yml` conoscono
le chiavi di configurazione di Spring Boot, e i file Java conoscono i bean e le
mappature delle richieste del progetto. Ottieni il completamento mentre scrivi una chiave, il
tipo, il valore predefinito e la descrizione della chiave al passaggio del mouse (hover), e una segnalazione delle chiavi e dei valori
sbagliati. L'aiuto viene dal language server Spring Boot di Spring
Tools, lo stesso server che usano VS Code ed Eclipse. Legge i metadati di configurazione
di ogni libreria nel classpath del progetto, quindi conosce anche le chiavi di quella
libreria.

Il resto di un progetto Spring Boot è Java, Maven e Gradle: vedi [Java](/docs/java)
per il suo language server, l'esecuzione e il debug (*Debug tramite strumento di build* esegue
`spring-boot:run` o `bootRun`), e [Maven](/docs/maven) e
[Strumenti di build](/docs/build-tools) per la build.

## Creare un progetto Spring Boot

**File → Nuovo progetto → Nuovo progetto Spring Boot…** (oppure **Spring Boot: Nuovo
progetto…** nella palette dei comandi, oppure **Nuovo → Progetto Spring Boot…** su una cartella
nell'albero del progetto) crea un nuovo progetto con
[Spring Initializr](https://start.spring.io), il servizio dietro il generatore di
progetti di Spring stesso. Il modulo chiede:

- il nome del progetto, la cartella in cui va, il suo group e il suo package
  (compilato a partire dal group e dal nome finché non lo cambi). La cartella
  parte accanto al progetto della finestra, non al suo interno; una cartella dentro un progetto
  è consentita, e il modulo lo dice;
- la build (Maven, oppure Gradle con il DSL Groovy o Kotlin), il linguaggio,
  la versione di Spring Boot, la versione di Java, il packaging (jar o war) e il
  formato della configurazione (`.properties` o YAML), ciascuno a partire da ciò che
  suggerisce start.spring.io;
- gli starter, raggruppati per categoria, ciascuno con la sua descrizione: scrivi per
  cercarli per nome, id, group o descrizione. <kbd>Enter</kbd> nella
  ricerca sceglie la prima corrispondenza (è evidenziata), e <kbd>Down</kbd> entra
  nell'elenco, dove <kbd>Space</kbd> o <kbd>Enter</kbd> sceglie la riga.
  Ciò che hai scelto appare come chip sopra l'elenco: fai clic sulla × di un chip, o premi
  <kbd>Enter</kbd> su di esso, per toglierlo. Uno starter che non funziona con la
  versione di Spring Boot scelta non viene elencato, e uno che avevi scelto viene escluso quando
  passi a una versione che non lo supporta: il modulo indica cosa ha
  escluso.

**Crea** (oppure <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
su macOS) scarica il progetto da start.spring.io, lo estrae nella
cartella e lo apre in una finestra propria. Il modulo resta aperto durante il download;
se non riesce, il motivo compare nel modulo e tutto ciò che hai scelto è ancora
lì per riprovare. Un progetto Java si apre sulla sua classe
dell'applicazione, con una configurazione di esecuzione **Spring Boot** che compila prima il progetto con
il suo wrapper Maven o Gradle. Un progetto Kotlin o Groovy si apre sul suo
file di build, senza configurazione di esecuzione, e la barra di stato dice come eseguirlo:
con **Debug tramite strumento di build** (`spring-boot:run` o `bootRun`). **Crea** resta disattivato finché la cartella
contiene qualcosa, e non sostituisce mai un file o una cartella che vi compaia nel
frattempo.

Ciò che scegli viene inviato a start.spring.io, che crea il progetto; il modulo
lo dice. Senza una connessione a start.spring.io il comando dice che non riesce a
raggiungerlo e non apre nulla. Per un progetto da un archetipo Maven, usa invece
**File → Nuovo progetto → Nuovo progetto Maven…** (vedi [Maven](/docs/maven)).

### Aggiungere starter a un progetto

**Spring Boot: Aggiungi starter…** nella palette dei comandi (oppure **Aggiungi starter…** nella
finestra strumenti Spring Boot) aggiunge starter al progetto in cui ti trovi, come
l'*Edit Starters* di IntelliJ IDEA:

1. Trova il `pom.xml`, il `build.gradle` o il `build.gradle.kts` del progetto (il
   più vicino sopra il file attivo, in un progetto che usa Spring Boot) e
   lo apre.
2. Chiede a Spring Initializr gli starter della versione di Spring Boot del progetto,
   letta dalla build: la versione di `spring-boot-starter-parent` o di
   `spring-boot-dependencies` in un pom, oppure la versione del plugin
   `org.springframework.boot` in una build Gradle. Quando il
   file di build non la indica, la versione viene da ciò che la build
   eredita: i pom padre di un modulo (e le loro proprietà), oppure la build radice di un
   sottoprogetto Gradle, il `pluginManagement` di `settings.gradle`, il
   version catalog (`gradle/libs.versions.toml`) o `gradle.properties`. Il
   modulo indica il file da cui è stata letta. Quando nulla la indica (un pom padre
   aziendale da un repository), Editora ti chiede la versione invece
   di usare la più recente di Initializr, i cui starter potrebbero non esistere nello
   Spring Boot della tua build.
3. Il selettore è quello di Nuovo progetto Spring Boot: gli starter raggruppati per categoria con
   le loro descrizioni, una ricerca in cui **Enter** sceglie la corrispondenza evidenziata e
   **Down** entra nell'elenco, e le tue scelte mostrate come chip. Gli starter che la
   build ha già, compresi quelli che una build Gradle indica tramite il suo version
   catalog (`libs.spring.boot.starter.web`), sono spuntati e segnati *nella
   build*. Scegli quelli da aggiungere e premi **Esamina le modifiche**.
4. La modifica si apre come diff: ogni starter scritto come lo scrive Initializr
   (scope, `optional` per un processore di annotazioni come Lombok, la
   versione quando Spring Boot non la gestisce), con il BOM di cui ha bisogno (un
   import in `dependencyManagement` in un pom, un `mavenBom` in Gradle, oppure una dipendenza
   `platform` quando la build non applica il plugin
   dependency-management di Spring) e qualsiasi repository in cui è pubblicato. Un
   processore di annotazioni va anche negli `annotationProcessorPaths` di un pom,
   perché JDK 23 non esegue alcun processore che si trovi solo nel class path: aggiunto ai
   percorsi che il pom ha, oppure, in un pom che non ne ha, a `maven-compiler-plugin`
   come lo scrive Initializr, con i processori noti a Initializr che la
   build ha già (con i percorsi impostati, Maven esegue solo i processori elencati
   lì; il diff lo dice). Il resto della build resta come l'hai scritto.
5. Accettala e la modifica va nella scheda del file di build, come un'unica modifica che
   puoi annullare; salva il file per mantenerla. Se il file è cambiato mentre guardavi,
   non viene aggiunto nulla.

Initializr conosce solo le versioni di Spring Boot che offre per i nuovi progetti (4.0
e successive su start.spring.io, al momento in cui scriviamo). Per un progetto più vecchio,
come uno Spring Boot 3, una scheda dice quali versioni serve quell'Initializr
e cosa puoi fare: aggiungere gli starter a mano, portare la build a una
versione che serve, oppure usare un Initializr che serve ancora la tua (**Spring
Boot: imposta URL di Initializr…**).

### L'Initializr della tua azienda

Se la tua azienda gestisce un proprio Spring Initializr, con starter e valori
predefiniti propri, imposta il suo indirizzo in **Impostazioni → Strumenti di build → Maven → URL
di Spring Initializr** (oppure esegui **Spring Boot: Imposta URL di Initializr…** nella palette
dei comandi), per esempio `https://start.example.com`. Il Nuovo progetto Spring Boot
successivo legge invece quell'Initializr, crea il progetto con esso, e lo indica
nel modulo e nella barra di stato. Svuota il campo per tornare a
start.spring.io.

L'indirizzo deve usare `https`, oppure `http` verso questo computer (`http://localhost:8080`,
per un Initializr che esegui tu stesso), perché il progetto che invia viene aperto e
il suo wrapper di build eseguito. Un altro indirizzo non viene usato: il campo delle Impostazioni diventa rosso
e dice perché, e il comando lo dice nella barra di stato. Ciò che un Initializr
offre viene riletto dopo un'ora, così una versione che abbandona smette di essere offerta
senza un riavvio. Per lo stesso motivo un'importazione delle impostazioni lascia
l'indirizzo che hai, e un agente IA collegato tramite MCP non può cambiarlo.

## Quali file

Un file va al server Spring Boot quando valgono entrambe queste condizioni:

- Il suo nome è uno di quelli di Spring Boot: `application.properties`, `application.yml` o
  `application.yaml`, l'`application-<profile>.properties` o il
  `.yml` di un profilo, oppure un file `bootstrap` delle stesse forme.
- Appartiene a un progetto Spring Boot: un `pom.xml`, `build.gradle` o
  `build.gradle.kts` nella sua cartella o in una cartella superiore (fino alla
  radice del repository) usa Spring Boot come padre, come BOM, come starter o come
  plugin Gradle. Conta un modulo il cui padre Spring Boot è dichiarato dalla build
  sopra di esso, e così una build Gradle che prende Spring Boot da un
  version catalog (`alias(libs.plugins.spring.boot)` o
  `libs.spring.boot.starter.web`, da `gradle/libs.versions.toml`).

Un file con lo stesso nome in un progetto Quarkus, Micronaut o Java semplice resta
dov'era: `.properties` con la sola evidenziazione, `.yml` sul server YAML.
Lo stesso vale per un file Spring Boot mentre il server Spring Boot non è installato o è
disattivato.

Il file mantiene la propria evidenziazione, il ripiegamento e la Struttura. Cambia solo il suo language
server: un `.yml` Spring Boot è servito dal server Spring Boot
invece che dal server YAML, come in VS Code.

## Installare il server

Il server è un unico programma Java, di circa 98 MB, scaricato da
`cdn.spring.io` di Spring e verificato con l'hash che Editora si aspetta. Installalo dal
banner sul primo file di configurazione Spring Boot che apri, dalla sua scheda in
Impostazioni → LSP (**Spring Boot**), oppure con **Installa: Language server…**.
Non ha alcun comando finché non è installato. L'installatore imposta il suo comando a
`java … -jar` con il jar scaricato. Editora lo esegue con il JDK scelto per
Maven, Gradle ed Esegui, che deve essere Java 21 o successivo.

Il server si avvia quando apri il primo file di configurazione Spring Boot o il primo file Java
di un progetto, non prima. Ci mette qualche secondo, e circa mezzo gigabyte di
memoria mentre è in esecuzione. Un progetto che non è un progetto Spring Boot non lo avvia mai.
[Doctor](/docs/doctor) si aspetta il server mentre è aperto un file di
configurazione Spring Boot.

## Cosa fa

- **Completamento** delle chiavi (scrivi `server.` per ogni chiave sotto di essa), e in YAML
  del livello successivo di una chiave.
- **Hover** su una chiave: il suo tipo, il valore predefinito e la descrizione.
- **Controlli**, segnalati mentre scrivi:
  - una chiave che nessuna libreria del classpath definisce, con la chiave reale più vicina
    quando ce n'è una (*Did you mean `server.port`?*);
  - un valore del tipo sbagliato (`server.port=eighty`);
  - la stessa chiave impostata due volte in un file;
  - YAML che non ha la forma che il valore di una chiave dovrebbe avere.

Le dipendenze del progetto devono essere scaricate perché il server conosca le loro
chiavi: compila il progetto una volta, oppure lascia che il server le risolva all'avvio.
Una chiave che viene da una tua classe `@ConfigurationProperties` è nota una volta
che il progetto è stato compilato con il processore di configurazione di Spring Boot.

## Nei file Java

I file `.java` di un progetto Spring Boot mantengono jdtls come language server (vedi
[Java](/docs/java)), e anche il server Spring Boot li serve, accanto a esso:

- **Completamento delle chiavi di configurazione** dentro `@Value("${…}")`: scrivi
  `@Value("${server.` per ogni chiave sotto `server.`.
- **Bean e mappature delle richieste in Vai al simbolo nell'area di lavoro**: cerca `@/`
  per elencare ogni mappatura delle richieste (`@/orders -- GET`), e `@+` per elencare ogni
  bean, ciascuno con il suo stereotipo (`@RestController`, `@Service`, …). Sceglierne
  uno apre la sua dichiarazione.
- **I controlli di Spring Boot stesso** sul codice Java, quando ne segnala, compaiono accanto
  a quelli di jdtls nell'editor e in Problemi.
- **Hover**: ciò che il server Spring Boot dice di un simbolo segue ciò che dice jdtls,
  sotto una linea.
- **Segni nel margine**: una foglia verde accanto alla dichiarazione di ogni bean (una
  classe `@Service`, `@Component`, `@Configuration`… oppure un metodo `@Bean`), e
  un globo blu accanto a ogni mappatura delle richieste. Passaci sopra con il mouse per sapere cos'è. Fai clic su una
  foglia per scegliere dove il bean viene iniettato o cosa inietta, e andarci;
  fai clic su un globo per aggiungere una richiesta per la mappatura al
  [Client HTTP](/docs/http-client). I segni vengono dall'indice del server
  Spring Boot, quindi compaiono quando è in esecuzione per il progetto, e lo
  seguono mentre salvi. Il segno di un plugin sulla stessa riga compare al loro posto.
- **Nessun "0 references" sui punti d'ingresso di Spring**: Spring chiama da sé il
  `main` dell'applicazione, i metodi di mappatura delle richieste, `@Bean`, `@EventListener` e
  `@Scheduled` e le sue classi stereotipo, quindi il
  "0 references" di jdtls sopra di essi viene nascosto. Un conteggio maggiore di zero compare comunque.

Tutto il resto (vai alla definizione, riferimenti, rinomina, correzioni rapide, formattazione,
lo schema della Struttura) resta solo di jdtls. La risposta del server Spring Boot a un
completamento viene attesa al massimo per un istante: una risposta lenta non trattiene mai le
voci di jdtls.

## Aggiornare all'ultima patch

Nel `pom.xml` di un progetto Maven, quando esce una release di patch più recente della
versione di Spring Boot del progetto (3.5.3 → 3.5.16, per esempio), il server Spring Boot lo
dice sulla riga del `<version>` del padre: **Aggiorna Spring Boot a 3.5.16…**.

Fai clic e il server calcola la modifica: ogni versione
`org.springframework.boot` nel pom, quella del padre e qualsiasi altra che hai scritto
tu, portata a quella release (usa OpenRewrite, come fa Spring Tools in
VS Code ed Eclipse). La modifica si apre in una scheda come diff del pom, con un
link alle note di rilascio:

- **Accetta** la applica al `pom.xml` aperto, come un unico passo che puoi annullare. Salva
  il pom perché la build la usi.
- **Modifica** ti permette di cambiare prima il testo proposto; **Accetta** applica allora
  il tuo.
- **Rifiuta**, o la chiusura della scheda, non cambia nulla.

La proposta viene dal server Spring Boot. Con un language server XML
(lemminx) installato, gira accanto a esso sul pom; senza, il server Spring Boot
serve il pom da solo, quindi la proposta compare comunque.

Nulla viene applicato senza questa revisione. La proposta segue il testo del pom: una volta
che indica l'ultima patch, la riga non dice più nulla. Vengono offerte solo le release di patch
(una nuova versione minor o major richiede più di un cambio di versione), e
solo per i progetti Maven; per le altre versioni, **Maven: Aggiorna versioni di dipendenze e
plugin…** elenca ciò che è più recente.

## Eseguire un'app Spring Boot

Una configurazione di esecuzione **App Spring Boot** esegue il `main` di un'applicazione Spring Boot
come fa una configurazione di classe main Java: Esegui, Debug, il selettore della
barra degli strumenti, i passi prima dell'avvio e le distribuzioni funzionano tutti allo stesso modo. I dati
in tempo reale (sotto) arrivano con Esegui e Riesegui; un'app avviata con Debug gira con le stesse
opzioni ma non viene collegata. Aggiunge, sotto **Classe principale**:

- **Profili**: i profili da attivare, come `dev, local`. Vengono passati
  come `--spring.profiles.active=dev,local`, prima degli argomenti del programma. Un tuo
  `--spring.profiles.active=…` negli argomenti del programma aggiunge i suoi
  profili a questi: Spring Boot unisce i due. Vuoto esegue il profilo
  predefinito. **Sfoglia…** elenca i profili per cui il progetto ha dei file
  (`application-<profile>.properties`, `.yml` o `.yaml`): scegline uno per aggiungerlo,
  oppure sceglilo di nuovo per toglierlo.
- **Dati in tempo reale** (attivo a meno che non lo deselezioni): l'app parte con JMX abilitato e
  i suoi endpoint actuator leggibili tramite JMX (non tramite HTTP), con il nome del suo
  progetto. È ciò che permette al server Spring Boot di leggere i bean, le
  mappature e l'ambiente di un'app in esecuzione. Ognuna di queste opzioni che imposti tu stesso in **Argomenti
  della JVM** viene mantenuta come l'hai impostata. Deselezionato, l'app gira senza nessuna di esse
  e non viene collegata.

Quando un progetto Spring Boot si apre senza alcuna configurazione di esecuzione, Editora
ne crea una per la sua classe `@SpringBootApplication` (nel progetto, o in un
modulo uno o due livelli di cartella più in basso) e lo dice nella barra di stato. Lo fa
una volta per progetto: eliminala, e non viene creata di nuovo. Un progetto che condivide
le sue configurazioni in `.editora/run-configurations.json` non ne riceve nessuna.

**Esegui: Salva configurazione di esecuzione…** (`run.saveConfig`) su una classe annotata
`@SpringBootApplication` crea una configurazione App Spring Boot. Nella
finestra Configurazioni di esecuzione di un progetto Spring Boot, anche **Aggiungi** ne crea una.

I dati in tempo reale richiedono l'actuator (`spring-boot-starter-actuator`) nella build del
progetto. Senza, l'app gira come al solito, e la scheda App in esecuzione lo dice
subito, con **Aggiungi actuator**: aggiunge lo starter al `pom.xml` del progetto
(o al blocco `dependencies` di primo livello della sua build Gradle) nell'editor,
come una modifica che puoi annullare. Salva il file ed esegui di nuovo l'app. Una build Gradle
senza un blocco del genere riceve invece la riga da aggiungere.

### I dati in tempo reale dell'app in esecuzione

Mentre gira l'app di una configurazione di esecuzione App Spring Boot, la scheda **App in esecuzione**
della finestra strumenti Spring Boot mostra ciò che l'app dice di sé:

- **Mappature delle richieste**: ogni mappatura con i suoi metodi come badge, come nella
  scheda Struttura, e il metodo che la gestisce, prima quelle dell'app, poi quelle di Spring (come `/error`), poi quelle
  dell'actuator. **Enter** o un doppio clic apre il sorgente del gestore (tramite
  la riga della scheda Struttura per la stessa mappatura). Il menu della riga di una mappatura ha
  **Apri** e **Nuova richiesta HTTP**, come nella scheda Struttura.
- **Bean**: ogni bean creato dall'app, prima i suoi.
- **Ambiente**: ogni proprietà e da dove viene. Spring Boot maschera
  i valori (`******`) a meno che l'app non li mostri. Per vederli mentre lavori,
  imposta `management.endpoint.env.show-values=always` in un profilo che esegui, mai
  in produzione.

Mentre gira, i file Java dell'app mostrano **note in tempo reale** dopo le loro righe, come
fanno le code lens, anche con le code lens disattivate:

- Su un bean, ciò a cui è collegato: `→ OrderController` (questo bean è iniettato
  lì) oppure `← OrderService` (quello è iniettato qui). Fai clic per vedere
  l'hover dell'app in esecuzione, con i dettagli.
- Su una mappatura delle richieste, il suo URL nell'app in esecuzione, come
  `http://127.0.0.1:8080/orders`. Fai clic per aprirlo nel browser.

Le note spariscono quando l'app si ferma.

Mentre non gira nessuna app avviata da Editora, la scheda propone **Esegui app Spring Boot**:
esegue la configurazione App Spring Boot del progetto, oppure ne crea prima una quando il
progetto non ne ha.

La scheda si collega quando l'app parte, e la lascia quando termina. Ci vogliono
alcuni secondi dopo l'avvio, mentre l'app si avvia: la scheda lo dice. Per trovare
l'app, il server Spring Boot guarda i processi Java del tuo utente
(tramite l'attach API del JDK) e si collega solo a quello avviato da Editora. Legge
i dati in tempo reale di un'app avviata dalla console di esecuzione. Un'app eseguita in una
scheda del Terminale o su una distribuzione non viene collegata.

## La finestra strumenti Spring Boot

**Finestra strumenti: Spring Boot** (`tool.springBoot`, anche nel menu **Finestra**)
mostra il progetto come lo vede il server
Spring Boot. Il suo pulsante è sulla barra laterale destra quando il progetto della finestra
è un progetto Spring Boot (il suo `pom.xml` o la sua build Gradle usa Spring
Boot, oppure, per una build multi-modulo, lo usa uno dei suoi moduli), e da nessun'altra
parte.

- Il **progetto**, i suoi **package**, e in ciascuno i gruppi che il server trova:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** e gli altri stereotipi Spring, ciascuno con l'elenco
  delle sue classi e dei suoi metodi, con un'icona per ogni tipo. Request Mappings si apre
  espanso, ogni mappatura con un badge per il suo metodo HTTP.
- **Filtra le righe** (sopra l'albero) restringe le righe a quelle il cui testo contiene
  ciò che scrivi, con le righe che le contengono. Svuotalo per riavere l'albero
  ripiegato com'era.
- **Fai doppio clic** su una riga, o premi **Enter** su di essa, per aprire il suo sorgente a quella
  riga.
- Su una mappatura delle richieste (una riga come `@/orders -- GET`), **Nuova richiesta HTTP**
  (il pulsante della richiesta nella barra degli strumenti, o il menu contestuale della riga) aggiunge una richiesta per essa al
  [Client HTTP](/docs/http-client): al file `.http` che hai aperto, altrimenti a
  una nuova scheda `requests.http`. Va a `http://localhost:<port>`. Mentre
  gira l'app che hai avviato da una configurazione di esecuzione Spring Boot, la porta è
  quella che il suo server web dice di aver preso nella console di esecuzione (*Tomcat started on port
  8081*), quindi il file di un profilo, un argomento `--server.port` e una porta casuale
  (`server.port=0`) sono tutti corretti. Altrimenti è la porta che l'app riceverebbe
  dalla configurazione di esecuzione Spring Boot della finestra (quella selezionata, altrimenti la
  prima): un argomento `--server.port`, un'opzione `-Dserver.port` o una variabile
  `SERVER_PORT` (la sua, o una che l'ambiente di Editora trasmette), altrimenti il `server.port` del progetto per i
  profili che attiva (il suo campo Profili, un argomento `--spring.profiles.active`,
  un'opzione `-D` o `SPRING_PROFILES_ACTIVE`; senza nessuno di questi, lo
  `spring.profiles.active` di `application.properties` o `.yml`; senza nulla
  del tutto, `default`). I profili inclusi (`spring.profiles.include`, o lo stesso
  argomento, opzione o variabile) vengono prima di quelli attivi, e ogni profilo
  porta i membri del suo gruppo (`spring.profiles.group.<name>`) subito dopo di sé.
  Come in Spring Boot, il file `application-<profile>` di un profilo prevale su `application`, l'ultimo
  profilo prevale sul primo, un file in `config/` prevale su uno accanto a esso,
  `.properties` prevale su YAML, e un documento di un file multi-documento conta solo
  per i profili indicati dal suo `spring.config.activate.on-profile`. Un
  segnaposto come `${PORT:8081}` viene risolto come farebbe Spring Boot: dagli
  argomenti, dalle opzioni `-D` e dalle variabili della configurazione (o dall'ambiente
  che l'app eredita dove gira), poi dalle proprietà dei file di configurazione
  stessi, poi dal suo valore predefinito. Dove gira decide quell'ambiente:
  questo computer per un progetto locale; l'host di un progetto remoto;
  e, per una configurazione che gira su una distribuzione, l'host di quella
  distribuzione, letto solo mentre una connessione a esso è aperta (Editora non
  si collega mai solo per questo, e non usa al suo posto le variabili di questo computer). 8080 quando nulla
  imposta una porta. Un `POST`, `PUT` o `PATCH`
  riceve un corpo JSON da compilare, e una variabile di percorso come `{id}` viene lasciata a
  te da sostituire.
- **Aggiorna** (la freccia della barra degli strumenti), oppure **Spring Boot: Aggiorna struttura**
  (`springBoot.refresh`), interroga di nuovo il server per la scheda in cui ti trovi. Raramente serve: quando salvi un file Java la
  finestra interroga di nuovo da sé, mantenendo l'albero come l'hai lasciato (ripiegamento,
  selezione, scorrimento) finché non arriva la nuova struttura.

La finestra mostra il progetto del file che hai aperto (un modulo, in una
build multi-modulo), altrimenti il progetto della finestra. Avvia il server Spring Boot
per il progetto quando non è ancora in esecuzione. In una build multi-modulo un solo
server, sulla radice della build, serve ogni modulo: la finestra strumenti, i file di
configurazione dei moduli e i loro file Java parlano tutti con esso. Una seconda finestra sullo
stesso progetto si unisce a quel server, come si unisce a jdtls, invece di avviarne un altro;
le note in tempo reale dell'app in esecuzione compaiono in ogni finestra che ha il file aperto. Quando non può, dice
perché: il progetto non è un progetto Spring Boot, il server è disattivato o non è
installato (con **Installa**), oppure la cartella non è attendibile.

## Sulla Mappa del progetto

In un progetto Spring Boot, la [Mappa del progetto](/docs/project-map-code#spring-beans-on-the-map)
segna con un piccolo punto verde i file che dichiarano bean Spring, e il suo
chip **Spring** li evidenzia. Con **Mostra dipendenze della selezione** attivo,
selezionare un file colora anche i file a cui sono collegati i suoi bean, e i file
i cui bean lo iniettano. Spring collega i bean per tipo, quindi un controller che inietta
un'interfaccia `OrderService` viene mostrato come utente del suo `OrderServiceImpl`, senza
alcun import tra i due.

La Mappa legge queste informazioni dall'indice del sorgente del server Spring Boot, quindi
l'app non deve essere in esecuzione. Interroga solo un server già in esecuzione per il
progetto, come lo è una volta aperto un file Java del progetto, e interroga di nuovo ogni
volta che l'indice del progetto del server cambia, come succede dopo che salvi un
file Java. Anche una finestra strumenti Spring Boot aperta mostra allora la nuova struttura.
Mentre il server è in esecuzione ma non ha ancora indicizzato il progetto, il chip **Spring**
appare attenuato e dice che è in attesa dell'indice.

## Per gli agenti: spring_beans, spring_mappings, spring_live

Tre strumenti di sola lettura permettono a un agente di rispondere a domande su Spring senza leggere
ogni file. Sono sia [strumenti MCP](/docs/mcp) sia strumenti
dell'[Agente di Editora](/docs/ai):

- **spring_beans** elenca i bean del progetto dall'indice del server: per ogni
  bean lo stereotipo, il tipo e il file, cosa inietta e a quale bean è collegata ogni
  iniezione, i bean che lo iniettano, e le sue mappature delle richieste.
  Un'iniezione collegata a nessun bean del progetto è un `@Value`, un bean che Spring
  Boot configura da sé, oppure uno mancante, il che risponde a "perché questo bean
  non viene iniettato?".
- **spring_mappings** elenca le mappature delle richieste: metodo, percorso, gestore e
  dove si trova. Risponde a "quale endpoint gestisce `/orders`?".
- **spring_live** legge le mappature delle richieste, i nomi dei bean o
  l'ambiente dell'app in esecuzione, come fa la [scheda App in esecuzione](#the-running-apps-live-data). I suoi
  valori delle proprietà sono mascherati come li maschera l'actuator.

I primi due lavorano sul progetto del file attivo, altrimenti sul progetto della
finestra, e avviano il server Spring Boot se non è in esecuzione. La prima
risposta può richiedere un minuto mentre il server indicizza il progetto.

## Convertire tra .properties e YAML

Con un `application.properties` aperto, **Strumenti → Spring Boot → Converti
.properties in YAML**, oppure **Spring Boot: Converti .properties in
YAML** (`springBoot.propertiesToYaml`) lo trasforma in `application.yml`, con le
stesse impostazioni: il testo del file diventa lo YAML e il file viene rinominato. **Spring
Boot: converti YAML in .properties** (`springBoot.yamlToProperties`) fa il
contrario. Ciascuno viene offerto solo mentre è attivo un file del tipo da cui
converte. La conversione è quella del server Spring Boot, come in VS Code ed Eclipse,
ed è un'unica modifica: **Annulla** la riprende.

- I commenti non sopravvivono alla conversione. Il nuovo file inizia con un commento che
  lo dice, ed elenca qualsiasi altra cosa la conversione abbia dovuto cambiare. Un esempio: una
  chiave impostata due volte diventa un elenco di entrambi i valori.
- Il file di un profilo mantiene il suo nome: `application-dev.properties` diventa
  `application-dev.yml`.
- La conversione si ferma, e lo dice, quando esiste già un file con il nuovo nome.

## Attendibilità

Per conoscere il classpath, il server costruisce il modello Maven del progetto, o il suo
modello Gradle, il che esegue gli script di build Gradle. In una cartella che non hai
reso [attendibile](/docs/trusted-folders), un file di configurazione Spring Boot resta sul
server del suo linguaggio semplice, e un file Java solo su jdtls, finché non rendi attendibile la
cartella (vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).

## Impostazioni

**Impostazioni → LSP → Spring Boot** attiva o disattiva il server, e contiene il suo
comando. Disattivarlo rimanda i file di configurazione Spring Boot al server del loro
linguaggio semplice, e lascia i file Java al solo jdtls.
