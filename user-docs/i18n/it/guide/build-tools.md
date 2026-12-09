---
title: Strumenti di build
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, la Clojure CLI, Leiningen e Babashka hanno ciascuno una finestra strumenti delle attività in stile IntelliJ che trasmette l'output a una console Output condivisa."
source: 3e07b8f857c6
---

Ogni strumento di build rilevato ha una propria **finestra strumenti delle attività** (il suo pulsante compare nella striscia
quando è presente il file marcatore dello strumento, agganciata a destra per impostazione predefinita): un
albero navigabile degli obiettivi, degli script o dei target dello strumento con una mini barra degli strumenti
(Esegui / Ricarica / Interrompi / Esegui personalizzato…).
Doppio clic o Enter esegue un'attività, e l'output arriva nella finestra condivisa **Output**,
che ha **una scheda per strumento** (creata alla prima esecuzione e
selezionata mentre è in corso), così due build in esecuzione contemporanea restano in schede separate
invece di mescolarsi. Dalla palette è disponibile anche un popup di azioni con ricerca
(`<tool>.showActions`, ad es. *Maven: mostra azioni*). `tool.<tool>` apre
la finestra delle attività; `tool.buildOutput` apre la console Output. È **attivo per
impostazione predefinita**, e ogni strumento resta inerte finché non viene trovato il suo file marcatore.

La console contiene più dell'output delle build. Oltre a una scheda per ogni strumento di build
ha una scheda **CI** per un [log di GitHub Actions fallito](/docs/github), e una scheda
**Git** e una **GitHub** con la trascrizione dei comandi `git` / `gh` che
Editora ha eseguito per te, ciascuno con il suo output, il codice di uscita e la durata.

Mentre una build è in corso, un indicatore di attività gira accanto al suo stato e nel titolo della sua scheda,
così anche una build in una scheda che non stai guardando mostra di essere in esecuzione; una scheda **Git**
gira mentre un clone trasmette il suo output. In **Risultati dei test** l'indicatore copre anche
la fase di compilazione prima che arrivi il primo test.

| Strumento | Marcatore | Azioni |
| --- | --- | --- |
| Maven | `pom.xml` | Fasi del ciclo di vita, profili (a tre stati: disattivato, `-P`, `-P!id`, con la condizione che attiva ciascuno), gli obiettivi associati di ogni plugin e l'elenco completo dei suoi obiettivi, un interruttore *Reactor* in un modulo, una sezione *Progetti* quando i file di build si trovano sotto la radice, ed *Esegui personalizzato…* |
| npm (la finestra **Script del pacchetto**) | `package.json` | Una voce per ogni nome in `scripts`, più `install` / `ci` |
| Cargo | `Cargo.toml` | Sottocomandi standard, target `[[bin]]` / `[[example]]` e un interruttore `--release` |
| Go | `go.mod` / `go.work` | Sottocomandi standard sull'intero modulo |
| Gradle | `build.gradle[.kts]` | Attività comuni, più *Carica tutte le attività…* |
| sbt | `build.sbt` | Attività comuni (`compile`, `test`, `run`, `clean`, `package`, …), più *Carica tutte le attività…*: `compile`, `test` e `run` di ogni sottoprogetto |
| Mill | `build.mill` (o un `build.sc` di Mill 0.x) | `__.compile`, `__.test`, `clean` e `resolve _`, più *Carica tutte le attività…*: `compile` e `run` di ogni modulo, e ogni modulo di test |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` e `clean` sulla cartella del progetto |
| Clojure CLI | `deps.edn` | Gli alias che eseguono qualcosa (`-M:test`, `-X:build`, `-T:build`), più la preparazione (`-P`), `deps tree`, `deps list` e il classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Ogni attività in `:tasks` (`bb run <task>`), più `bb tasks` |

Maven, Gradle e Mill preferiscono il launcher del progetto stesso, `./mvnw` / `./gradlew` /
`./mill`, e ripiegano su `mvn` / `gradle` / `mill` nel tuo `PATH`. sbt
esegue `sbt` e Scala CLI `scala-cli` dal tuo `PATH`; sbt esegue ogni attività come un unico
comando batch (`sbt compile`), che con sbt 2 avvia il server di sbt in
background e lo mantiene per l'attività successiva. *Carica tutte le attività…* esegue lo strumento una volta
per elencare la build (`sbt projects`, `mill resolve __.compile`), il che richiede
un po' di tempo la prima volta. Un progetto `package.json` usa il proprio gestore di pacchetti
(npm, pnpm, yarn o bun); vedi
[npm e altri gestori di pacchetti](#npm-and-other-package-managers).

Una build esegue codice fornito dal repository, con i tuoi privilegi, oltre
all'attività che scegli: un `./mvnw`, `./gradlew` o `./mill` incluso nel repository, i plugin del pom
e i file sotto `.mvn/`, ogni script di build Gradle, `build.sbt` e
`project/` di sbt e `build.mill` di Mill (codice Scala che la build compila ed esegue),
il `project.clj` di Leiningen e i suoi plugin, `:init` e
`:depends` di un'attività Babashka, le opzioni JVM che un alias di `deps.edn` aggiunge (come un `-javaagent`),
gli script `build.rs` e le macro procedurali di Cargo, le macro e i plugin del compilatore
che una compilazione Scala CLI esegue, e gli script `pre` e `post` di npm, gli hook di
installazione e uno yarn che il repository fornisce tramite lo `yarnPath` di `.yarnrc.yml`. Per questo
la **prima build di qualsiasi tipo** in una cartella che non hai reso attendibile chiede conferma una volta,
sia che esegua il launcher del repository sia il tuo `mvn`, `sbt`,
`mill`, `lein`, `cargo` o `npm`. La richiesta **Attendibilità dell'area di lavoro** elenca ciò che ha
trovato: lo script del launcher, le coordinate dei plugin del pom (i primi otto, poi
"e altri *n*"), i file `.mvn/`, gli script di build Gradle, i file di build di sbt e Mill
con una meta-build `mill-build/`, i file di opzioni del launcher
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), le impostazioni di Cargo e
del gestore di pacchetti (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), e un file di progetto
`.editora/settings.json` che sostituisce il comando di build, con il comando che
imposta. L'attendibilità viene ricordata
per la cartella che contiene il wrapper, altrimenti per il progetto aperto, e per le
cartelle al suo interno; un modulo non copre mai di nascosto uno script un livello più su. L'intestazione della
finestra delle attività mostra **Attendibile** o **Non ancora attendibile** con un
pulsante **Revoca**. La stessa domanda precede *Carica tutte le attività…*, Risultati dei test,
la build prima di Esegui e Debug, Esegui e Debug su un file di un progetto Leiningen,
`deps.edn`, `bb.edn` o Scala CLI o di una build sbt o Mill, una
[configurazione di esecuzione](/docs/run-debug#what-a-configuration-can-launch) npm, e
il ripiego sul classpath di Maven. Rifiutare annulla l'esecuzione; non viene eseguito nulla di più discreto
al suo posto. Controlla o revoca l'attendibilità in
[Cartelle attendibili](/docs/trusted-folders). Solo per le build Go non viene
chiesto nulla: `go build` non esegue mai il codice di un modulo, e `go run` e `go test`
lo eseguono perché è l'attività che hai scelto.

Scegli il JDK usato per Maven in **Impostazioni → Strumenti di build → JDK predefinito**.
Il selettore trova i JDK installati nei percorsi standard della piattaforma e tramite SDKMAN, asdf, mise, Jabba e le installazioni gestite da JetBrains;
**Predefinito di sistema** continua a usare `JAVA_HOME` / `PATH`. La scelta fornisce sia
`JAVA_HOME` sia l'eseguibile `java` corrispondente alle attività Maven, alla risoluzione del
classpath di Maven, a Esegui e Debug di Java e ai comandi prima dell'avvio, e lo stesso JDK
esegue sbt, Mill, Scala CLI ed Esegui e Debug di Scala, il Maven della procedura guidata
[Nuovo progetto Maven](/docs/maven#new-maven-project) e il
[server Maven per `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Anche un file Java senza strumento di build (un file isolato, o una cartella di progetto senza
`pom.xml` né build Gradle) viene eseguito e sottoposto a debug con esso, ed è il JDK predefinito
del [language server Java](/docs/java#language-server): il
JDK per cui compila quei file, da cui mostra i sorgenti del JDK, e su cui esegue le importazioni
Gradle. Con **Predefinito di sistema**, usano il `java` nel tuo `PATH`. Un JDK
predefinito modificato raggiunge subito un language server in esecuzione, senza riavvio.
Una configurazione di esecuzione salvata può sostituirlo per un progetto o un avvio. Con
**Predefinito di sistema** e senza `JAVA_HOME`, il programma avviato da un'esecuzione Maven usa il
`java` nel tuo `PATH`, che potrebbe non essere la versione con cui Maven ha compilato.
Il comando prima dell'avvio di una configurazione di esecuzione Java viene eseguito nella radice del progetto,
qualunque sia la directory di lavoro della configurazione, così un passo `mvn compile` o
`gradle classes` trova il file di build.

## JDK, Maven, Gradle, sbt e GraalVM del progetto

Un progetto può indicare il proprio JDK, Maven, Gradle, sbt e GraalVM, così chiunque
lo apra compila con le stesse versioni. Editora li legge, in quest'ordine per
ogni strumento:

1. **Le impostazioni di progetto di Editora** (`toolchain` in `.editora/settings.json`),
   applicate solo in una [cartella attendibile](/docs/trusted-folders).
2. **I file del progetto**, come li legge [jkit](https://jkit-project.dev/):
   `jkit.toml` (o `.jkit.toml`), oppure `.sdkmanrc`, `.tool-versions`
   (asdf, mise) e `.java-version` insieme. Quando jkit è installato, Editora
   lo chiede a jkit stesso (`jkit status`), così editor, shell e CI concordano;
   senza jkit, Editora legge `.sdkmanrc`.
3. La tua scelta nelle Impostazioni (il **JDK predefinito** visto sopra), altrimenti il `PATH`.

Il JDK trovato in questo modo esegue Esegui e Debug di Java, le build Maven e Gradle e il
language server Java; il Maven, Gradle o sbt esegue le build di quel progetto quando
non ha un wrapper. Le versioni vengono cercate tra ciò che jkit e SDKMAN hanno installato
e ogni altro JDK sulla macchina. Quando il progetto ne indica uno che non è
installato, la riga di stato lo segnala una volta; **Toolchain Java: Installa gli strumenti
del progetto** (`toolchain.installProjectTools`) lo installa con `jkit sync`.

**Toolchain Java: Imposta il JDK del progetto…** (e Maven, Gradle, sbt, GraalVM) sceglie un'installazione
e chiede dove conservare la scelta: `jkit.toml` (scritto da `jkit pin`,
letto da jkit ovunque), `.sdkmanrc`, o le impostazioni di progetto di Editora. Un nuovo
`jkit.toml` subentra, per jkit, a `.sdkmanrc`, `.tool-versions` e
`.java-version` della cartella, quindi le versioni che fissavano vengono prima copiate al suo interno.
Scegliere **Il mio (Impostazioni)** rimuove la scelta del progetto da tutti e tre.

### jkit

[jkit](https://jkit-project.dev/) installa e cambia JDK, Maven, Gradle e
sbt. Editora lo pilota tramite il suo output `--json`: ogni comando jkit è nella
Palette dei comandi sotto **Toolchain Java**, e in **Strumenti ▸ Toolchain Java**.
Sono attivi nella finestra Nessun progetto e in un progetto in cui è stato trovato Maven, Gradle,
sbt, Mill, Scala CLI o una build Clojure; in qualsiasi altro progetto sono
disattivati.

| Comando | jkit |
| --- | --- |
| Installa un JDK / GraalVM / Maven / Gradle / sbt con jkit… | `jkit search`, `jkit install` |
| Sincronizza il progetto con jkit | `jkit sync` (prima una prova a secco; le build che jkit non può verificare solo se lo chiedi) |
| Mostra lo stato di jkit | `jkit status`: la versione fissata di ogni strumento, cosa sceglie e i suggerimenti di jkit |
| Aggiorna le installazioni di jkit | `jkit upgrade` (la build più recente di ogni versione installata) |
| Mostra le installazioni di jkit… / Imposta il predefinito di jkit… / Rimuovi un'installazione di jkit… | `jkit list`, `jkit use --global`, `jkit remove` |
| Rimuovi le build vecchie di jkit… | `jkit prune` |
| Impostazioni di jkit… / Imposta il fornitore JDK o GraalVM predefinito di jkit… / Attiva/disattiva il cambio di jkit al cd | `jkit config` |
| Verifica la configurazione (e la rete) di jkit | `jkit doctor` |
| Aggiungi jkit alla mia shell… | `jkit hook --install` |
| Aggiorna jkit | `jkit self-update` |

**Impostazioni → Strumenti di build → jkit** imposta il programma jkit (se vuoto, `jkit` viene cercato nel
`PATH`), mostra se è stato trovato e rimanda a **Impostazioni di jkit…** e
**Verifica configurazione**. Le impostazioni di jkit stesso (i fornitori predefiniti, il cambio con `cd`)
si trovano nel `~/.jkit/config.toml` di jkit; lì un valore impostato da una variabile d'ambiente
prevale e viene mostrato ma non si può modificare. La sezione Strumenti di build di
[Doctor](/docs/doctor) ha una riga jkit con il primo problema che `jkit doctor` trova.
Editora richiede jkit 0.4.0 o successivo per le sue impostazioni e per **Aggiorna jkit**; un jkit
più vecchio lo segnala.

In un [progetto remoto](/docs/remote#allowing-a-host-to-run-commands), le build e le esecuzioni dei test
Maven, Gradle, npm, Cargo e Go partono sull'host, tramite la stessa
connessione SSH, con output e Arresta come per una build locale (la console Output
non accetta input: una build non è interattiva). I wrapper vengono cercati sull'
host, e Java è quello dell'host (o la **Cartella del JDK** impostata per quell'host in
Impostazioni → Remoto), mai il JDK predefinito locale. Anche un comando **Maven** si può impostare
lì per ogni host, accanto alla cartella del JDK, per un host il cui `PATH` trova il
`mvn` sbagliato o nessuno.

Un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
o, su Windows, [in una distribuzione WSL](/docs/remote#tools-in-wsl-windows) esegue
lì le sue build e le esecuzioni dei test allo stesso modo, con i wrapper, Java e
l'ambiente trovati all'interno. Il wrapper eseguito lì è il `./mvnw` POSIX o
`./gradlew`, anche quando Editora stesso gira su Windows.

Il rilevamento analizza direttamente il file marcatore, senza avviare una shell e senza nuove
dipendenze, quindi è istantaneo e funziona offline. Attiva o disattiva ciascuno in **Impostazioni → Strumenti
di build**.

La scheda di ogni strumento lì ha un campo **Comando personalizzato** con **Sfoglia…** e una
riga **Rilevato** per il programma che un'esecuzione usa quando il progetto non ha un wrapper:
il comando personalizzato, altrimenti il comando dello strumento stesso. Per esempio *mvn: trovato
(/usr/bin/mvn)* o *gradle: non trovato*. Un comando personalizzato scritto male viene comunque salvato;
la riga mostra che non è stato trovato. Sotto, **Progetto** indica se il progetto del
file attivo usa lo strumento e, per Maven e Gradle, quale programma esegue davvero una
sua build: *./mvnw (attendibile)*, *./mvnw (non ancora attendibile)*, *mvn
nel PATH*, oppure il comando personalizzato. La sezione Strumenti di build di [Doctor](/docs/doctor)
dice lo stesso. La riga del comando è disattivata mentre quello strumento è spento.

La stessa pagina ha **Compila prima di Esegui e Debug** (attivo): in un progetto Maven o Gradle,
Esegui, **Debug: Esegui il debug della classe principale…** e Debug su una configurazione di esecuzione prima
compilano con lo strumento di build (`compile` o `compileJava`, o la variante di test per
una classe sotto `src/test`), come descritto in
[Eseguire la classe principale di un progetto](/docs/run-debug#running-a-projects-main-class).
Una configurazione di esecuzione con un proprio passo prima dell'avvio esegue quel passo al suo posto.
Disattivalo ed Esegui avvia qualunque cosa contenga `target/classes`, mentre Debug compila
con il language server Java.

Debug su un file (**Debug: Avvia / Continua** in un file Java, o il
Debug ▶ del margine) compila sempre con il language server Java, e si ferma in caso di errori di
compilazione. In un
progetto Gradle il language server scrive le sue classi in `bin/` nella cartella del
progetto, quindi aggiungi `bin/` al tuo `.gitignore`. I daemon Gradle che avvia per
le sue importazioni si fermano dopo 10 minuti di inattività.

## Clojure

Un `deps.edn` riceve una finestra delle attività **Clojure CLI**. Un alias con `:main-opts` è
elencato come `-M:<alias>`, uno con `:exec-fn` come `-X:<alias>`, e uno con solo
`:ns-default` come lo strumento `-T:<alias>`; un alias che aggiunge solo dipendenze o
percorsi non esegue nulla da solo e non viene elencato. Seguono i comandi della CLI stessa:
scaricare le dipendenze (`clojure -P`), stampare l'albero e l'elenco delle dipendenze,
e stampare il classpath.

Un `project.clj` riceve una finestra **Leiningen** con le attività `lein` comuni. Un
`project.clj` è codice Clojure, quindi i suoi alias e le attività dei suoi plugin non vengono
letti; eseguili con *Esegui personalizzato…*.

Un `bb.edn` riceve una finestra **Babashka** con una voce per ogni attività nel suo `:tasks`,
nell'ordine del file, eseguita come `bb run <task>`. Le attività private (un nome che inizia con `-`)
vengono escluse, come le esclude `bb tasks`.

I tre strumenti eseguono `clojure`, `lein` e `bb` dal tuo `PATH`, o il comando
personalizzato nelle loro schede delle Impostazioni. Le loro attività di test trasmettono l'output alla console Output;
la finestra Risultati dei test non legge l'output dei runner di test Clojure. L'esecuzione e il
debug di un singolo file Clojure sono trattati in
[file Clojure](/docs/clojure#running).

## npm e altri gestori di pacchetti

Gli script di `package.json` sono nella finestra strumenti **Script del pacchetto**
(`tool.npm`). Ogni riga mostra il nome di uno script; passa il mouse sopra per vedere il comando che
esegue. Eseguine uno con doppio clic o Enter. Gli script vengono eseguiti come
`<manager> run <name>`, dove il gestore è quello che usa il progetto:

1. il campo `packageManager` di `package.json` (per esempio `"pnpm@9.12.0"`);
2. altrimenti il lockfile: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, un lockfile
   `bun` → bun;
3. altrimenti npm.

In un **workspace** (un monorepo), un pacchetto membro non ha un lockfile proprio, quindi
Editora sale fino alla radice del workspace che ha il campo `packageManager`,
il lockfile o un `pnpm-workspace.yaml`, e si ferma alla radice del progetto. Un membro
di un workspace pnpm esegue quindi pnpm, non npm, e non gli viene mai proposto
`npm install`. `install` da un membro viene eseguito nella cartella del membro; pnpm, yarn
e npm 7 o successivo trovano da soli la radice del workspace. Le configurazioni di esecuzione
di tipo npm usano lo stesso gestore.

I suoi comandi sono **Script del pacchetto: mostra azioni** (`npm.showActions`),
**Script del pacchetto: esegui attività personalizzate…** (`npm.runCustom`), **Script del pacchetto:
interrompi** (`npm.stop`), **Script del pacchetto: ripeti ultima esecuzione** (`npm.rerunLast`) e
**Script del pacchetto: aggiorna package.json** (`npm.refresh`). **Vista: Attiva/disattiva
Script del pacchetto** (`view.toggleNpmSupport`) attiva o disattiva la finestra, il suo popup di azioni
e la sua scheda Output.

La scheda **Node.js** in **Impostazioni → Strumenti di build**, appena
sopra la scheda npm, ha il campo **Node.js**: il Node.js per Esegui, gli script npm,
Debug, i language server e gli script HTTP. Se lo lasci vuoto, Editora usa `node`
nel tuo `PATH`. Il `.nvmrc` o `.node-version` di un progetto prevale sul campo
quando nvm ha quella versione (vedi
[Quale Node.js viene eseguito](/docs/javascript-typescript#running)). La scheda si può modificare
anche mentre il debug JavaScript è disattivato.

La scheda npm nella stessa pagina indica il gestore
che usa il progetto attivo e il perché, per esempio *pnpm (pnpm-lock.yaml)*. Il suo
**Comando personalizzato** si applica solo quando indica quello stesso gestore, o è uno
script wrapper tuo; un comando personalizzato `npm` non fa eseguire npm a un progetto pnpm o yarn.

La finestra mostra sempre il `package.json` del progetto stesso: aprire un file dentro
`node_modules` non la fa passare agli script di quella dipendenza.

![package.json aperto accanto alla finestra strumenti Script del pacchetto: radice della build npm, un campo filtro, la sezione Scripts con start, build, test e lint, e una sezione Common con install e ci](/screenshots/docs/package-scripts.png "Script del pacchetto elenca gli script del package.json del progetto, più install e ci; il doppio clic ne esegue uno.")

**Quando manca qualcosa,** la console Output spiega come risolvere invece di
mostrare un errore di Java:

- un npm mancante dice di installare Node.js (npm è incluso);
- un pnpm o yarn mancante dice quale file lo ha richiesto, e di eseguire
  `corepack enable` (corepack è incluso in Node.js) o di installarlo;
- un bun mancante dice di installarlo da bun.sh;
- uno script che fallisce mentre il pacchetto non ha `node_modules` suggerisce di eseguire
  prima `<manager> install`;
- un `package.json` che non si riesce a leggere indica dove si trova l'errore.

Le esecuzioni arrivano nella scheda **Script del pacchetto** della finestra Output, che mostra
i colori stampati dallo script e il Node.js con cui gira, come
**Node.js 24.18.1**. La scheda, e la console Esecuzione di una configurazione
di script npm, iniziano con la riga di comando eseguita, e la barra di stato indica
il gestore che ha eseguito, per esempio *pnpm completato con successo*.

Gli script usano lo stesso Node.js di [Esegui](/docs/javascript-typescript#running): la
cartella di quel Node.js viene messa per prima nel `PATH` dello script, e viene eseguito l'npm che si trova accanto.
Quindi anche il `node` chiamato dai comandi dello script è lo stesso Node.js. Arresta
invia prima Ctrl+C (SIGINT), così lo script e i suoi processi figli possono fare
pulizia.

## Altro sulle build

- [Maven](/docs/maven): la finestra strumenti Maven: cosa legge l'albero, profili, moduli, ogni obiettivo dei plugin, il menu Build e la console Output, i nuovi progetti Maven e l'aggiornamento delle versioni.
- [Esecuzione dei test](/docs/test-runner): esegui e fai il debug dei test dal margine o dalla finestra Risultati dei test, con risultati in tempo reale, riesecuzione dei test falliti e framework Java, Python, JavaScript, Go, Rust e altri.
