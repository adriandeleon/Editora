---
title: Eseguire programmi
description: "Esegui file dal margine, esegui la classe principale di un progetto e salva configurazioni di esecuzione, in locale, su un host remoto o in un container."
source: 831d3358d5ac
---

Questa pagina tratta l'esecuzione dei programmi e il salvataggio delle configurazioni di esecuzione. Breakpoint,
esecuzione passo passo e la finestra Debug sono in [Debug](/docs/debugging), e ciò che è
specifico di un linguaggio è nella sua pagina sotto **Linguaggi** nella barra laterale.

## Eseguire file

Puoi eseguire programmi Java in un solo file, script Python, Node.js, Deno e di shell,
file Groovy, Kotlin, Clojure, Scala, PHP, Ruby, Elixir, PowerShell e Dart,
e programmi C, C++, Go e Rust, anche con i
[servizi di linguaggio](/docs/lsp) disattivati. Un ▶ verde compare nel margine di un
file eseguibile:

- un **file sorgente Java compatto** (JEP 512, un `.java` con un
  `void main` di primo livello) o un file Java senza estensione con uno shebang
  `java --source 25+`,
- un **programma Java in un solo file**: un `.java` fuori da un progetto Maven o Gradle
  la cui prima classe ha un `static void main(String[] args)`. Il ▶ si trova su quel
  `main`, ed Esegui file esegue il file con il launcher dei sorgenti
  (`java Hello.java`), che prima lo compila in memoria. Un main `public` gira
  su JDK 11 o successivo; uno che non è `public` richiede JDK 25. Il launcher esegue
  la prima classe del file, quindi un `main` in una classe successiva non riceve alcun ▶. In un
  progetto Maven o Gradle il `main` di una classe viene invece eseguito tramite la build, dal
  suo ▶ (vedi [Eseguire la classe principale di un progetto](#running-a-projects-main-class)),
- uno script **Python** (il ▶ si trova sulla guardia `if __name__ == "__main__"`,
  scritta in un verso o nell'altro, con l'uno o l'altro tipo di virgolette o tra parentesi; vedi
  [script Python](/docs/python#running)),
- un file **JavaScript o TypeScript** (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) o uno script il cui shebang indica `node` (vedi
  [script Node.js](/docs/javascript-typescript#running)). In un
  progetto **Deno** (la cartella più vicina sopra il file con un `deno.json` o
  `deno.jsonc`), il file viene eseguito con `deno run --allow-all` da quella cartella,
  e un file di test con `deno test`,
- uno script di **shell**: `.sh`, `.bash`, `.zsh`, `.ksh` e gli altri tipi
  di shell, o un file il cui shebang indica una shell (vedi
  [script di shell](/docs/shell#running)). I file di avvio che una shell legge invece
  di eseguire, come `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` e `.envrc`, non ricevono alcun ▶.
- uno script o una classe **Groovy** (`.groovy`): il ▶ si trova sul suo
  `static void main` quando ne ha uno, altrimenti sulla prima riga. Vedi
  [script Groovy](/docs/groovy#running).
- uno script **Kotlin** (`.kts`, `.main.kts`), con il ▶ sulla prima riga, o un
  file `.kt` con un `fun main` di primo livello, con il ▶ su quella riga. Vedi
  [file Kotlin](/docs/kotlin#running).
- un file **Clojure** (`.clj`, `.cljc`, `.bb`, o uno script con uno shebang `clojure` o
  `bb`): il ▶ si trova sul suo `(defn -main` quando ne ha uno, altrimenti sulla
  prima riga. I file EDN (`deps.edn` e simili), `project.clj` e
  ClojureScript (`.cljs`) non ricevono alcun ▶. Vedi [file Clojure](/docs/clojure#running).
- un programma **Scala**: il ▶ si trova su un `@main def`, un `object … extends App`
  o il `def main(args: Array[String])` di un object, e sulla prima riga di uno
  script `.sc`. Una definizione di build (`build.sbt`, `build.mill`, `build.sc`) non ne
  riceve. Vedi [file Scala](/docs/scala#running).
- uno script **PHP** con codice proprio, l'`index.php` di un'app web, l'`artisan` di
  Laravel (il ▶ sulla prima riga), o un file di test PHPUnit (il ▶ sulla sua
  classe). Un file che contiene solo classi non ne riceve. Vedi [file PHP](/docs/php#running).
- uno script **Ruby**, un file RSpec o Minitest, o il punto di ingresso di un'app Rails o Rack,
  come `config.ru`. Un file che contiene solo classi, moduli e metodi non ne riceve.
  Vedi [file Ruby](/docs/ruby#running).
- un file di test **Elixir** (`…_test.exs`, il ▶ sul suo `defmodule`) o uno script
  (`.exs`, il ▶ sulla prima riga): `mix test` o `mix run` in un progetto Mix,
  `elixir file` fuori da un progetto. Un modulo (`.ex`) non riceve alcun ▶. Vedi
  [Elixir](/docs/elixir#running).
- uno script **PowerShell** (`.ps1`), il ▶ sulla prima riga, eseguito con `pwsh`.
  Un modulo (`.psm1`) o un file di dati (`.psd1`) non ne riceve. Vedi
  [PowerShell](/docs/powershell#running).
- un programma **C, C++, Go o Rust**: un file C o C++ isolato, o uno di un progetto CMake o
  Make, con un `main`; un file Go di `package main` (o un file di test Go);
  un file Rust di un pacchetto Cargo con un `main`. Esegui file lo compila come
  fa [Debug del file](/docs/debugging#start-debugging) (`cc -g -O0` per un file C isolato, la
  build del progetto stesso altrimenti) ed esegue il programma nella console Esecuzione, con
  il suo output e il codice di uscita.
- un file **Dart** con un `main` di primo livello, eseguito con `dart run`, o con
  `flutter run` in un'app Flutter. Vedi [Dart](/docs/dart#running).

Fai clic sul ▶, usa *Esegui file* nel menu contestuale, o premi il tasto di **Esegui file**
(`file.run`: `C-c r` in Emacs, Ctrl+Shift+B in VS Code). L'output
arriva nella finestra strumenti **Esecuzione** (`M-9`), che accetta lo **stdin**, così
i programmi da console funzionano. Fai doppio clic su una **riga di stack trace** per andare al
file e alla riga: frame JVM da codice Java, Kotlin, Groovy, Scala e Clojure
(e il `at my-app.core/f (core.clj:4)` di Clojure stesso), frame Python e Node, ed
errori di shell come `deploy.sh: line 12: …`. Un frame Node o un errore di `tsc` si apre
anche alla sua colonna, anche per il percorso `file://` di un modulo ES e per un percorso con spazi.
Per Python questo copre i frame di traceback di qualsiasi file (anche uno script senza estensione
`.py`), le posizioni `app.py:12:` negli avvisi e nell'output di pytest, mypy o Ruff,
e le righe `> app.py(12)` di pdb; i frame `<stdin>` e `<frozen …>` non hanno
alcun file da aprire.

La prima riga della console, in tono attenuato, è il comando che ha avviato uno script o
un'esecuzione di test: quale interprete è stato eseguito, con quali opzioni, su quale file.

![hello.py con una freccia di esecuzione verde nel margine sulla sua guardia __main__, e sotto la finestra strumenti Esecuzione che mostra l'etichetta del runtime Python 3.13, Processo terminato con codice di uscita 0, la riga di comando attenuata e l'output dello script](/screenshots/docs/run-file.png "Uno script Python dopo un'esecuzione: il ▶ nel margine, l'etichetta del runtime e la riga di comando sopra l'output.")

La console interpreta i codici di terminale stampati dai programmi: i colori vengono resi con i
colori del tema, un ritorno a capo (`\r`) riscrive la riga corrente così una
barra di avanzamento resta su una riga sola, e `clear` svuota la console. Gli altri codici
del cursore vengono scartati. Arresta termina il programma e tutto ciò che ha avviato, e la
console mostra poi **Arrestato**. Su macOS e Linux, un programma Python o Node.js
(e npm, pnpm, yarn o bun) avviato su questo computer riceve prima Ctrl-C
(SIGINT), così può fare pulizia (i blocchi `finally` e gli handler `atexit`
di un programma Python vengono eseguiti), e viene terminato solo se è ancora in esecuzione poco dopo.

La console conserva l'output più recente. Quando un programma stampa più in fretta di quanto la
console riesca a mostrare, alcune righe vengono saltate (il programma non viene mai rallentato),
ma l'ultima schermata è sempre completa, e la console segnala che parte dell'output
è stata saltata. Quando la console raggiunge il suo limite di dimensione, scarta l'output
più vecchio e lo segnala in cima. **Termina input** nell'intestazione della console, o
`Ctrl+D` nel campo di input vuoto, chiude l'input del programma, così un ciclo che
legge righe fino alla fine dell'input può terminare (*Esegui: Termina l’input del programma*,
`run.endInput`).

Mentre un programma è in esecuzione, un piccolo **indicatore di attività** gira accanto allo stato della finestra Esecuzione,
dall'avvio (compreso il comando prima dell'avvio di una configurazione) finché il
programma termina, viene interrotto o non riesce a partire, così uno script che stampa poco
non sembra bloccato. Il pulsante Esecuzione nella striscia delle finestre strumenti mostra lo stesso
indicatore sulla sua icona, che segnala un'esecuzione in corso anche con la finestra Esecuzione chiusa o
un'altra finestra aperta al suo posto.

### Con quale runtime gira un programma

Accanto allo stato, la finestra Esecuzione indica il runtime con cui gira il programma:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** o **GNU Make 4.4.1**. Un runtime Java mostra anche la sua
distribuzione (Temurin, Corretto, Zulu, GraalVM CE e altre) quando il JDK
ne indica una. Passa il mouse sul nome per il testo di versione del runtime stesso e, per Java,
la cartella del JDK.

Il nome viene proprio dal programma che l'esecuzione avvia, interrogato nella cartella dell'esecuzione
e con il suo ambiente. Il JDK di una configurazione di esecuzione, il `python` di un
ambiente virtuale, una versione scelta da pyenv e il runtime di un host remoto o di un container
sono quindi ciò che mostra, invece di ciò che viene per primo nel tuo
PATH. Compare un momento dopo l'avvio (il programma non lo
aspetta), resta dopo che il programma è terminato, e viene sostituito dall'esecuzione successiva. Un semplice
script `sh` e un programma compilato non mostrano alcun runtime, e nemmeno il
comando prima dell'avvio di una configurazione.

Un frame **Java** cliccato nella console Esecuzione, Test o Build viene risolto dal
language server, così un frame dentro una dipendenza o nel JDK apre il suo sorgente
invece di segnalare "non trovato". I frame del tuo codice si aprono come al solito, e
il confronto per nome di file gestisce ciò che il server non sa collocare, oltre a ogni
traccia non Java.

Passa **argomenti del programma** per file con `file.runWithArgs` (ricordati tra
un'esecuzione e l'altra e riusati dal debugger), e ripeti l'ultima esecuzione con `run.rerun`.
Ripeti salva prima il file che esegue, anche quando un'altra scheda è in primo piano. *Esegui: Cerca
nell’output* (`run.findInOutput`) apre una barra di ricerca sulla console Esecuzione, con ogni
corrispondenza evidenziata.

L'output dei log viene colorato parte per parte, come lo mostrerebbe un terminale: il
timestamp, il livello, l'id del processo, il thread, il logger, le eccezioni che un
messaggio nomina, e i frame di uno stack trace con le loro posizioni `File.java:12`.
I formati di Spring Boot, Logback, Log4j, java.util.logging e del `logging` di Python
vengono letti così come sono; una riga che il programma ha colorato da sé mantiene i propri colori.
Il pulsante **Filtra** (l'imbuto), o *Esegui: Filtra l’output*
(`run.filterOutput`), apre la barra dei filtri del [visualizzatore di log](/docs/log-viewer) sulla
console: un livello minimo, uno schema di righe da mostrare e uno da nascondere. Una
riga ERROR mantiene il suo stack trace, e l'output che arriva mentre è impostato un filtro
viene filtrato man mano che arriva. Chiudi la barra per rivedere tutto.
Gli argomenti vengono separati come li separa una shell: metti tra virgolette un argomento che
contiene spazi (`"two words"` o `'two words'`), e metti una barra rovesciata prima di uno
spazio, una virgoletta o una barra rovesciata per mantenerli (`O\'Brien`). Dentro le virgolette doppie, `\"`
e `\\` sono sequenze di escape; una barra rovesciata prima di qualsiasi altro carattere resta, così un
percorso Windows come `C:\tools\x.exe` viene mantenuto come l'hai digitato. Una virgoletta non chiusa
interrompe l'esecuzione con un messaggio invece di unire il resto della riga in un unico
argomento. `$NAME` in un argomento viene passato così come è scritto.
Un file sorgente Java compatto richiede JDK 25 o successivo; un programma in un solo file richiede
il JDK indicato sopra. Editora controlla l'esatto launcher scelto prima
dell'esecuzione, e uno shebang senza estensione può richiedere una release dei sorgenti più recente.

Il JDK che esegue Java è quello del progetto quando ne indica uno, altrimenti
**Impostazioni → Strumenti di build → JDK predefinito**, altrimenti il `java` nel tuo `PATH`. Un
progetto lo indica in `.sdkmanrc`; in `jkit.toml`, `.tool-versions` o
`.java-version` quando [jkit](/docs/build-tools#jkit) è installato; oppure in
`.editora/settings.json` in una cartella attendibile (vedi
[JDK del progetto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Quel JDK è usato da Esegui, Debug, la risoluzione del classpath di Maven, le attività Maven e
i passi prima dell'avvio, sia in un progetto Maven sia per un file o una cartella Java senza
Maven né Gradle, e il language server Java compila per esso. I JDK
installati vengono trovati nei percorsi consueti della piattaforma e nei comuni gestori
di versioni. Il campo **JDK** di una configurazione di esecuzione può ereditare quella scelta o
sostituirla per una sola configurazione. Un JDK
predefinito modificato raggiunge subito un language server in esecuzione, senza riavvio.

### Esegui con traccia

**Esegui: Esegui con traccia** (`run.trace`, anche nel menu Esegui e nel menu contestuale
dell'editor su uno script di shell) esegue lo script di shell attivo con `-x`,
mantenendo l'interprete dello shebang. Con bash, ogni comando viene stampato prima
di essere eseguito, con il suo file e la sua riga:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Fai doppio clic su una riga di traccia per aprire quella riga. Le righe di traccia sono attenuate, non
mostrate come errori. Anche uno script eseguito da `sh` o `dash` viene tracciato, ma le sue righe di traccia
non portano file né riga, perché quelle shell non sanno stamparli. Gli script zsh e
gli script in altri linguaggi non si possono tracciare.

Per tracciare una [configurazione di esecuzione](#run-configurations), metti `-x` nelle sue
**Opzioni dell’interprete**; le righe di traccia rimandano al sorgente allo stesso modo.

### Esecuzione su un host remoto

Un file in una [cartella remota](/docs/remote) viene eseguito sul suo host, quando quell'host
[può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands); altrimenti
Esegui lo segnala quando lo avvii. Remoto è in Beta. Questo copre Esegui su un file, la classe principale
di un progetto Java (il ▶ nel margine, *Esegui la classe principale*, o una configurazione salvata, con il class
path fornito dal `jdtls` o dal Maven dell'host), e le configurazioni di script, make e npm
di un progetto remoto. Uno script di shell gira con l'interprete
indicato dal suo shebang, trovato sull'host, e anche Esegui con traccia funziona lì; i
prompt `read -p` descritti sopra compaiono solo in un'esecuzione locale. Output, input e
Arresta funzionano come in un'esecuzione locale, tramite la stessa connessione SSH, e un makefile nella radice di un progetto remoto
mostra la barra degli strumenti delle configurazioni di esecuzione come in locale. La
directory di lavoro di una configurazione è una cartella sull'host.

Viene usato il `java` dell'host, o la **Cartella del JDK** impostata per quell'host in
Impostazioni → Remoto. Il tuo JDK predefinito locale e il JDK sostitutivo di una configurazione
sono percorsi su questa macchina, quindi non vengono inviati all'host.

Uno script o una configurazione Python gira con l'**Interprete** della
configurazione, l'interprete scelto per il progetto, o la venv del progetto
sull'host (una cartella `.venv`, `venv`, `env` o `.env` lì). Senza nessuno di questi,
usa il **Python per Esegui e i test** dell'host da Impostazioni → Remoto → Questo host
(vedi [Remoto](/docs/remote#what-runs-on-the-host)), poi l'**Interprete
Python** in **Impostazioni → LSP → Python** quando è un semplice nome di comando
invece di un percorso su questa macchina, poi il `python3` dell'host. `PYTHONPATH` riceve
la radice del progetto e la sua cartella `src/`; il `PYTHONPATH` dell'host non viene
mantenuto, perché Editora non lo conosce. Arresta termina un programma remoto
subito, senza il Ctrl-C che riceve prima un programma Python locale.

Uno script Node.js viene eseguito lì dalla cartella del suo pacchetto, la cartella più vicina sopra
di esso sull'host con un `package.json`, come avviene in locale. Questo vale anche in un
container e in WSL. Un `.nvmrc` o `.node-version` sull'host sceglie il suo
Node.js dall'nvm dell'host (vedi [script Node.js](/docs/javascript-typescript#running)).

Anche un progetto su questa macchina può essere eseguito su un host: imposta **Esegui
su** di una configurazione su una [distribuzione](/docs/deployments), ed Editora copia ciò che è cambiato nel
progetto in una cartella sull'host prima di ogni esecuzione, poi vi esegue il programma.

### Esecuzione in un container o in WSL

Un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
o, su Windows, [in una distribuzione WSL](/docs/remote#tools-in-wsl-windows) esegue
lì i suoi programmi: Esegui su un file, una classe principale e ogni tipo di configurazione
di esecuzione, con il `java`, gli interpreti e l'ambiente che ha il container o
la distribuzione. Output, input e Arresta funzionano come in un'esecuzione locale, e Arresta termina
ciò che il programma ha avviato all'interno. I file vengono passati con i nomi che
hanno all'interno, e una directory di lavoro assoluta di una configurazione viene letta come una
cartella lì dentro. Container e WSL fanno parte di [Remoto](/docs/remote), che è in
Beta.

Uno script Python sceglie il suo interprete come su un host remoto: l'**Interprete**
della configurazione, la scelta del progetto, o la venv del progetto (una creata dentro
il container o la distribuzione, indicata con il suo percorso lì), altrimenti il `python3`
trovato all'interno. Arresta lo termina subito, come su un host remoto.

## Eseguire la classe principale di un progetto

Oltre ai singoli file, **Esegui: Esegui la classe principale…** (`run.mainClass`) e
**Debug: Esegui il debug della classe principale…** (`debug.mainClass`) scelgono una qualsiasi classe principale nel
**progetto Maven o Gradle** del file attivo e la eseguono nella console Esecuzione o ne fanno il debug
con i breakpoint. Un ▶ verde compare anche nel margine accanto a ogni
`public static void main`, e il menu contestuale dell'editor offre
*Esegui '….main()'* e *Debug di '….main()'* (**Debug: Esegui il debug della classe principale al
cursore**, `debug.mainClassAtCaret`).

**Esegui: Esegui il contesto al cursore** (`run.context`; Ctrl+Shift+F10, o ⌃⇧R su
macOS, nelle mappe IntelliJ) esegue ciò in cui si trova il cursore: il test al
cursore (l'intera classe di test quando il cursore è sopra la sua dichiarazione), altrimenti il
`main` della classe come fa il suo ▶, altrimenti il file. Una classe Java che non ha né l'uno né l'altro lo segnala.

Sotto ci sono due percorsi, scelti automaticamente:

- Con il **language server Java** configurato, Editora gli chiede le
  classi principali e il classpath risolto del progetto. È il percorso rapido, su tutto il progetto, ed
  è l'unico che permette il debug. In una cartella che non hai reso attendibile il
  server gira senza la build, quindi conosce solo le classi del JDK e i
  sorgenti del progetto (vedi
  [Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).
- Senza di esso, il semplice **Esegui** ripiega sullo **strumento di build**: Maven risolve il
  classpath (`compile dependency:build-classpath`) ed esegue il
  `main` del file, e Gradle delega alla sua attività `run`, o `bootRun` in un progetto
  Spring Boot. In una build Maven multimodulo il ripiego trova il
  reactor del modulo tramite i `<modules>` dei pom (conta un aggregatore un livello più in basso, o una
  cartella `modules/` senza un pom proprio; la ricerca non esce mai
  dal progetto aperto) e, quando la radice elenca il modulo, esegue dalla radice
  con `-pl <module> -am`, così un sottomodulo che dipende da un modulo fratello non installato
  si esegue comunque. Un modulo che il reactor non contiene viene compilato da solo, e una build che
  fallisce con "Could not find the selected project in the reactor" viene ritentata
  per il solo modulo; la console Esecuzione indica quale modalità è stata usata. I
  profili e i flag selezionati nella finestra Maven vengono aggiunti (il suo interruttore *Reactor* non
  lo è: il ripiego lo decide da sé). Il Maven che esegue è quello che esegue la
  finestra Maven (`./mvnw` una volta reso attendibile, il comando personalizzato, altrimenti `mvn` nel
  tuo `PATH`), nella console Esecuzione: il suo output arriva lì, Arresta lo termina, e
  una seconda esecuzione viene rifiutata mentre è in corso. Quando fallisce, lo stato cita
  la prima riga `[ERROR]` di Maven. Il classpath del programma contiene solo gli scope compile e
  runtime; una classe sotto `src/test` riceve il classpath di test. Il
  programma gira con il `java` del JDK predefinito; se non ne è selezionato nessuno, con
  `$JAVA_HOME/bin/java`, quello con cui ha compilato Maven, e solo senza un
  `JAVA_HOME` con il `java` del tuo `PATH`.

Il ripiego compila mentre risolve il classpath, e in un progetto Maven o
Gradle su questo computer anche il percorso del language server **compila prima**:
il `compile` di Maven (`test-compile` per una classe sotto `src/test`) o il
`compileJava` di Gradle (`compileTestJava`) viene eseguito nella console Esecuzione o Debug prima
dell'avvio, tramite il wrapper del progetto una volta reso attendibile, il comando personalizzato o
lo strumento nel tuo `PATH`. La compilazione Maven parte dalla radice del reactor con
`-pl <module> -am` quando la radice elenca il modulo, altrimenti dal solo modulo, e
porta con sé i profili e i flag selezionati nella finestra Maven, come fa il ripiego.
Una build fallita annulla l'avvio, così un clone appena fatto non
si ferma con `ClassNotFoundException` e un file modificato non esegue mai il
binario precedente. Per saltare questa build, disattiva **Compila prima di Esegui e Debug**
in **Impostazioni → Strumenti di build** (è attivo per impostazione predefinita); una configurazione di esecuzione con un proprio
[passo prima dell'avvio](#a-step-before-the-launch) mantiene quel passo e non viene
compilata due volte. Un avvio eseguito senza la build stampa un suggerimento di compilare quando
la JVM non trova la classe principale.

## Eseguire i test

Un file di test ha un ▶ accanto a ogni test che contiene, nei linguaggi i cui test
Editora esegue. **Esegui il test al cursore** (`test.runAtCaret`) esegue il test in cui si trova il
cursore, **Esegui il debug del test al cursore** (`test.debugAtCaret`) ne fa il debug, ed
**Esegui i test** (`test.run`) esegue l'attività di test dello strumento di build. I risultati riempiono
la finestra [Risultati dei test](/docs/test-runner), con una riga per test
da rieseguire, sottoporre a debug o aprire. La pagina di ogni linguaggio sotto **Linguaggi** indica quali
framework di test esegue.

## Configurazioni di esecuzione

Una configurazione di esecuzione salva come viene avviato qualcosa: un nome, cosa
avviare, gli **argomenti del programma**, gli **argomenti della JVM**, le **variabili d'ambiente**, un
**JDK sostitutivo** facoltativo e una directory di lavoro.

Le configurazioni di esecuzione appartengono a un [progetto](/docs/workspace#projects): ogni
finestra di progetto conserva il proprio elenco. La finestra Nessun progetto non ne ha; lì, uno
script o un file Java compatto si esegue dal suo ▶ nel margine o con **File: Esegui**
(`file.run`), come descritto in [Eseguire file](#running-files).

**Ambiente** accetta coppie `KEY=value`, con virgolette ed escape come gli
[argomenti del programma](#running-files). `$NAME` e `${NAME}` in un valore vengono espansi
in quella variabile: una impostata prima nello stesso campo, oppure l'ambiente
che il programma riceverebbe comunque, quindi `PATH=/opt/tools/bin:$PATH` aggiunge una cartella al
`PATH` reale. Le virgolette singole mantengono `$` così com'è. In un progetto remoto, una
variabile che non è impostata prima nel campo viene passata all'host così come è scritta.

Una voce `@path`, senza `=`, carica un **file `.env`**, come fa l'`envFile` di VS Code:
`@.env`, oppure `"@config/dev env/.env"` tra virgolette quando il percorso contiene spazi.
Un percorso relativo è relativo alla directory di lavoro della configurazione. Il file
contiene un `NAME=value` per riga, letto come lo leggono gli strumenti dotenv:

- le righe vuote e quelle che iniziano con `#` vengono saltate, e un `export` prima
  del nome viene eliminato;
- un valore tra virgolette singole viene preso così com'è scritto;
- un valore tra virgolette doppie espande `$NAME` e `${NAME}`, e legge `\n`, `\t`,
  `\"` e `\\` come sequenze di escape;
- un valore senza virgolette termina a un commento ` #`, viene ripulito dagli spazi, ed espande `$NAME` e
  `${NAME}`.

Un nome viene espanso in una variabile impostata prima nel file o nel campo, altrimenti nell'
ambiente che il programma riceverebbe comunque. Le variabili del file vengono impostate dove
si trova la voce, quindi un `NAME=value` successivo ne sostituisce una e può usarla
come `$NAME`: `@.env DEBUG=1` mantiene i valori del file ma attiva `DEBUG`. Quando
il file non si può leggere, Esegui e Debug si fermano prima dell'avvio, e la barra di
stato indica la configurazione e il file, come *Configurazione "API":
impossibile leggere il file di ambiente /home/me/api/.env*.

Una **Directory di lavoro** relativa è relativa alla radice del progetto, e una vuota
indica la radice del progetto, tranne che per uno script Python: quello gira nella
cartella dello script stesso, come fa il suo ▶ nel margine. Anche un percorso di script relativo è relativo
alla radice del progetto, qualunque sia la directory di lavoro.
Esegui segnala una directory di lavoro o uno script che non esiste, e apre la
configurazione sul campo da correggere.

**Esegui su** sceglie dove gira la configurazione: **Questo computer**, o una delle
[distribuzioni](/docs/deployments) del progetto, una cartella su un host SSH in cui il
progetto viene copiato prima dell'esecuzione. **Distribuzioni…** accanto apre l'elenco.

### Cosa può avviare una configurazione

Scegli un **Tipo** nella finestra **Configurazioni di esecuzione** del progetto:

| Tipo | Avvia |
| --- | --- |
| Classe main Java | un `main` del progetto, tramite il language server o lo strumento di build |
| App Spring Boot | il `main` di un'applicazione Spring Boot, come si esegue una classe main Java, con i suoi profili attivi e i dati in tempo reale attivi (vedi [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Script Python | un file `.py` con il Python del progetto (vedi [script Python](/docs/python#running)) |
| Modulo Python | un modulo per nome, come fa `python -m app.main`, dalla radice del progetto |
| Script di shell | uno script con l'interprete indicato dal suo shebang (o `bash`), a meno che **Interprete** sia impostato |
| Script Node.js | un file `.js` o `.ts` con Node.js |
| Script Groovy | un file `.groovy` con `groovy`, sul JDK della configurazione; i suoi argomenti della JVM vanno in `JAVA_OPTS` |
| File Kotlin | uno script `.kts` con `kotlinc -script`, o un programma `.kt` compilato ed eseguito con `java -jar`, sul JDK della configurazione |
| Script Clojure | un file Clojure con lo strumento [scelto da Esegui file](/docs/clojure#running), sul JDK della configurazione; i suoi argomenti della JVM vanno alla JVM del programma (argomenti `-J` per la Clojure CLI, `JVM_OPTS` per Leiningen) |
| Scala (Scala CLI) | un file `.scala` o `.sc` con Scala CLI, sul JDK della configurazione; i suoi argomenti della JVM vengono passati come `--java-opt` |
| Programma C / Programma C++ | un file C o C++, compilato come lo compila Debug: il suo progetto CMake o Make, o il file da solo con `cc` o `c++` |
| Programma Go | il pacchetto di un file Go (o il file da solo fuori da un modulo); un file di test esegue tutti i suoi test |
| Programma Rust (Cargo) | il pacchetto Cargo di un file Rust; un file di test esegue tutti i suoi test |
| Programma Dart (dart o flutter) | un file Dart con `dart run`, o con `flutter run` in un'app Flutter, come lo esegue [Esegui file](/docs/dart#running) |
| Destinazione make | un target in un makefile |
| Script npm | uno script di `package.json` per nome, eseguito con il gestore di pacchetti del progetto |

Una configurazione C, C++, Go, Rust o Dart indica un file sorgente e lo compila come
fa Debug, poi Esegui avvia il programma nella console Esecuzione (o in una
scheda Terminale) e Debug lo avvia con CodeLLDB (GDB quando è il debugger C e C++),
Delve o il debugger dell'SDK Dart. Entrambi usano gli argomenti, le variabili d'ambiente, la directory
di lavoro e il passo prima dell'avvio della configurazione; una directory di lavoro vuota è la cartella che Debug
usa per il file. Queste configurazioni compilano e girano solo su questo computer,
non su un host remoto, in un container o in una distribuzione, ed Esegui su un file Go
di un pacchetto diverso da `main` segnala che il file non ha alcun programma da eseguire.

Il modulo **mostra solo i campi usati dal tipo selezionato**. Una classe main Java
non ha il campo Script / destinazione; una configurazione Python, Node.js, di shell, Make o npm
non ha Classe principale, Modulo, Argomenti della JVM né JDK, e una Groovy,
Clojure o Scala mantiene di questi solo Argomenti della JVM e JDK. Un campo nascosto
mantiene il suo valore, quindi cambiare tipo e tornare indietro non fa perdere nulla. Un file Python,
Node.js, di shell, Groovy, Clojure o Scala si può scegliere con **Sfoglia…**
accanto a Script / destinazione;
uno script dentro il progetto viene salvato relativo alla radice del progetto. Una configurazione
Clojure senza directory di lavoro gira nella cartella del suo progetto. Per una
configurazione npm, **Sfoglia…** elenca invece gli script del `package.json`.

Una configurazione di classe main Java ha **Sfoglia…** accanto a **Classe principale**: scegli un
file `.java` e il suo nome di classe completo viene compilato, quindi
`src/main/java/test/App.java` dà test.App. Il nome viene da un metodo `main`
dichiarato nel file, oppure dal package e dal nome del file. Una
configurazione ancora chiamata "Nuova configurazione", o chiamata come la classe che
avviava prima, viene rinominata come la nuova classe; un nome che hai digitato viene mantenuto.

Una configurazione **Script Node.js** ha **Script**, **Opzioni di Node.js** (come
`--max-old-space-size=4096`), **Node.js**, gli argomenti del programma e
l'ambiente. Se lasciato vuoto, **Node.js** viene scelto come lo sceglie Esegui (vedi
[script Node.js](/docs/javascript-typescript#running)), e una directory di lavoro vuota è la
cartella del pacchetto, la più vicina con un `package.json`. Un percorso **Node.js** che
non esiste interrompe l'esecuzione con un messaggio che lo indica, e la
configurazione si apre così puoi correggerlo. **Prima del lancio** può eseguire prima un comando,
come `npm run build`.

Una configurazione **Script npm** esegue `<manager> run <name>`, con i suoi argomenti
dopo `--`. Il gestore è quello che usa il progetto (npm, pnpm, yarn o bun), come
nella finestra [Script del pacchetto](/docs/build-tools#npm-and-other-package-managers),
quindi anche un membro di un workspace pnpm esegue pnpm. Il comando npm impostato in
Impostazioni → Strumenti di build si applica solo quando indica quello stesso gestore, o è uno
script wrapper. Uno script di pacchetto esegue anche i suoi script `pre` e `post`, quindi
Esegui e Debug su una configurazione npm ti chiedono prima di
[rendere attendibile la cartella](/docs/trusted-folders), come fa la finestra Script del pacchetto;
rifiutare non esegue nulla.

Una configurazione di shell ha anche **Interprete** e **Opzioni dell’interprete**.
Se lasciati vuoti, decide lo shebang dello script (vedi [script di shell](/docs/shell#running));
se impostati, lo sostituiscono, per esempio `/opt/homebrew/bin/bash` con `-eu`. Le sole opzioni
mantengono l'interprete dello shebang e ne sostituiscono le opzioni.

Anche una configurazione di script o di modulo Python li ha. **Interprete** indica il
Python per questa configurazione (funziona un percorso relativo alla radice del progetto, come
`.venv-311/bin/python`); se lasciato vuoto, viene usato il Python del progetto, scelto
come descritto in [script Python](/docs/python#running). Le **Opzioni dell’interprete** vanno
tra l'interprete e lo script, per esempio `-X dev -W error`. Una configurazione di modulo
Python accetta il nome del modulo in Script / destinazione, la parte dopo
`python -m` (per esempio app.main).

Le configurazioni di script e make **non richiedono un language server**.
Si può fare il debug di ogni tipo tranne Script di shell e Destinazione make: Java, script
e modulo Python, script Node.js, script npm, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust e Dart. Il debug di una configurazione Node.js
o npm avviene come la avvia Esegui, con lo stesso Node.js,
gestore di pacchetti, cartella e ambiente (vedi
[Debug di JavaScript e TypeScript](/docs/javascript-typescript#debugging)).
Il debug di una configurazione Node.js o npm di un progetto remoto non è ancora
supportato. Debug su qualsiasi altro tipo lo segnala. Per una configurazione di shell dice di
aprire il suo script Bash e [farne il debug lì](/docs/shell#debugging), o di usare
[Esegui con traccia](#run-with-trace).

### Il selettore nella barra degli strumenti

La barra degli strumenti ha un menu a discesa delle configurazioni con **Esegui**, **Debug** e **Interrompi**
accanto; la tua scelta viene ricordata tra un riavvio e l'altro. Il menu a discesa termina con
**Modifica configurazioni…**, che apre la finestra separata Configurazioni di esecuzione
con la configurazione che avevi selezionato già evidenziata. La stessa finestra è
disponibile come **Esegui: Modifica configurazioni di esecuzione…** (`run.editConfigs`).

Senza alcuna configurazione selezionata, il menu a discesa indica invece l'ultima esecuzione, come
*HelloApp (ultima esecuzione)* dopo un ▶ nel margine, e il suo pulsante **Esegui** la avvia
di nuovo, come fa **Esegui: Ripeti ultima** (`run.rerun`). Salvala con **Esegui: Salva configurazione
di esecuzione…** per conservarla.

Avviare un file o una configurazione apre sempre e porta in primo piano la finestra strumenti
**Esecuzione**. Se quel processo è già attivo, Esegui riporta la sua console esistente
invece di nascondere l'output utile dietro un messaggio di occupato.

Il gruppo compare solo in una finestra di progetto in cui potresti avviare qualcosa: un
file di build Maven, Gradle, npm, Cargo o Go *dentro* il progetto, o un makefile
nella sua radice. Qualsiasi cosa tu abbia già salvato mantiene comunque il gruppo visibile,
perché a una configurazione basta un metodo `main` e una semplice cartella Java
può contenerne uno. I comandi della palette funzionano in ogni progetto in ogni caso. La
finestra Nessun progetto non mostra mai il gruppo, e i suoi comandi delle configurazioni di esecuzione dicono
di aprire un progetto.

Ogni configurazione **diventa anche un vero comando**, quindi compare nella palette
per nome e le si può assegnare una scorciatoia da tastiera propria in Impostazioni → Mappature tasti, allo
stesso modo delle [macro](/docs/macros) e degli
[strumenti esterni](/docs/external-tools) salvati.

### Un passo prima dell'avvio

Una configurazione può indicare un comando da eseguire prima, come una build o un passo di
generazione del codice. Un
**codice di uscita diverso da zero annulla l'avvio**, così un binario obsoleto non viene mai eseguito per errore.
Il passo gira nella directory di lavoro della configurazione; per uno script Python
con una directory vuota, gira nella radice del progetto. Il passo di una configurazione Java
gira sempre nella radice del suo progetto, qualunque sia la directory di lavoro, perché di solito
è una build.

Il passo può indicare uno strumento di build invece di un programma: `maven:compile` o
`gradle:compileJava` esegue quell'obiettivo o quell'attività tramite il Maven o il
Gradle del progetto stesso (il suo wrapper una volta reso attendibile, il comando personalizzato, altrimenti lo strumento nel tuo
`PATH`), risolto al momento dell'esecuzione, così la configurazione salvata non congela un
comando che diventa obsoleto quando il tuo Maven si sposta. Un progetto generato da
[Nuovo progetto Maven](/docs/maven#new-maven-project) memorizza `maven:compile`
e lascia vuota la directory di lavoro, il che indica la radice del progetto. Una configurazione
Java salvata compila e gira nel modulo a cui appartiene il nome del suo progetto (l'`artifactId`
del pom) o il file sorgente della sua classe principale, qualunque file sia
attivo quando la esegui.
Una configurazione Java con un proprio passo esegue quel passo invece della
build automatica prima di un avvio.

### Esecuzione in una scheda Terminale

L'opzione **Console** di una configurazione, **Esegui in una scheda Terminale**, esegue il suo
programma nella finestra strumenti [Terminale](/docs/terminal#run-and-debug-programs-in-a-terminal)
invece che nella console Esecuzione. Usala per i programmi che disegnano sullo
schermo, leggono singoli tasti o chiedono una password, che richiedono un vero terminale.
Funziona per ogni tipo, su questo computer, sull'host del progetto e nel suo
container o distribuzione WSL.

- **Il passo prima dell'avvio** gira comunque prima nella console Esecuzione.
- **La scheda** prende il nome della configurazione. Quando il programma termina, la scheda
  resta, con il codice di uscita del programma nell'angolo, e anche la barra di stato indica
  il codice di uscita. Chiudere la scheda mentre il programma è in esecuzione chiede prima conferma.
- **Gli strumenti propri della console Esecuzione non si applicano.** I link degli stack trace, l'etichetta
  del runtime, Termina input e Arresta appartengono alla console. Ripeti ripete l'ultima esecuzione
  che ha usato la console, quindi dopo un'esecuzione nel terminale non è disponibile fino alla
  successiva esecuzione nella console.

### Condividerle con il tuo team

| Azione | Comando |
| --- | --- |
| Scriverle nel progetto | `run.exportConfigs` |
| Reintegrare quelle del progetto | `run.importConfigs` |

**Esporta le configurazioni nel progetto** le scrive in
`.editora/run-configurations.json` dentro il progetto, dove possono essere
incluse nei commit insieme alle [impostazioni condivise](/docs/workspace) del progetto.
**Importa** le reintegra **per nome**, così importare due volte non crea duplicati e
la modifica di un collega aggiorna una configurazione invece di raddoppiarla.

#### Cosa contiene il file

Esporta scrive ogni configurazione della finestra, e le
[distribuzioni](/docs/deployments#sharing-them) del progetto, sostituendo il file. È semplice
JSON, un oggetto per configurazione:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` è `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` o `dart`. Un campo omesso è vuoto, e un
campo vuoto indica il valore predefinito descritto sopra. I percorsi relativi in `target` e
`workingDir` sono relativi alla radice del progetto.

Prima di includerlo in un commit:

- **Anche i percorsi della macchina viaggiano.** Un JDK (`jdkHome`), un percorso di interprete o di Node.js
  (`interpreter`), o il file della chiave di una distribuzione vengono scritti come li hai impostati,
  quindi un percorso che esiste solo sul tuo computer fallisce su quello di un collega. Lascia
  questi campi vuoti per usare il valore predefinito di ogni macchina. Un interprete Python può anche essere
  un percorso relativo alla radice del progetto, come `.venv/bin/python`.
- **I valori dell'ambiente vengono scritti come li hai digitati.** Tieni i segreti fuori da una
  configurazione che condividi.
- **Un file che non si riesce a leggere conta come vuoto.** Una modifica a mano che rompe il
  JSON fa dire a Importa che non ci sono configurazioni condivise, invece di
  indicare l'errore. Le chiavi sconosciute vengono ignorate.

### Crearle e modificarle

La finestra **Configurazioni di esecuzione** (`run.editConfigs`, o **Modifica
configurazioni…** nel menu a discesa della barra degli strumenti) è un editor elenco-dettaglio per
l'elenco, ed
**Esegui: Salva configurazione di esecuzione…** ne crea una dalla palette;
**Esegui: Configurazione di esecuzione…** ne esegue una ed **Esegui: Elimina configurazione di esecuzione…**
ne rimuove una.

![La finestra Configurazioni di esecuzione con una voce hello.py nell'elenco e il suo modulo: Nome, Tipo (Script Python), Script, Interprete, Opzioni dell’interprete, Argomenti del programma, Directory di lavoro, Ambiente, Prima del lancio, Console ed Esegui su](/screenshots/docs/run-configurations.png "Aggiungi parte dal file aperto: qui una configurazione Script Python, precompilata da hello.py.")

**Aggiungi** (`run.addConfig`) parte dal file che stai guardando invece che da una
voce vuota. Per uno script Python, Node.js o di shell attivo aggiunge una configurazione
di quel tipo per lo script, con il nome del file; anche un file C, C++, Go o Rust riceve
una configurazione del suo tipo. Con un makefile in primo piano, Aggiungi crea una configurazione **Destinazione
make**, e con un `package.json` una **Script npm**, ciascuna impostata
per girare nella cartella di quel file. Anche un file Python, di shell, Node.js, Groovy, Kotlin, Scala o
Clojure non ancora salvato riceve una configurazione del suo tipo, e un
file che nessun tipo avvia (una nota, un file C#) ne riceve una Java. La casella **Tipo** mostra
ogni tipo con l'icona che hanno i suoi file nelle schede e nell'albero Progetto. Per un file Java
precompila la classe principale dal file Java attivo (o quella che la tua build Gradle
dichiara come `mainClass`, `mainClass.set(…)`, o il vecchio `mainClassName`), dà alla
configurazione il nome di quella classe, e mette il cursore nel campo che ha ancora
bisogno di te. Aggiungere due volte dallo stesso file ti dà "App" e "App (2)" invece
di due voci con lo stesso nome.

**Esegui: Salva configurazione di esecuzione…** salva la classe principale del file Java attivo, o lo
script Python, Node.js o di shell attivo, con gli argomenti del programma del file. Per
uno script, Aggiungi e Salva scrivono in **Directory di
lavoro** la cartella in cui lo esegue il suo ▶ nel margine, così la configurazione gira esattamente come fa il ▶. Resta vuota quando
quella cartella è la radice del progetto, e per uno script Node.js, che gira dalla
cartella del suo pacchetto.

Eseguire una configurazione **incompleta** apre il suo modulo sul campo da
compilare, invece di indicare il problema e lasciarti cercarlo. Gli argomenti della JVM
e le variabili d'ambiente valgono sia per Esegui sia per Debug. Prima che una configurazione
di script venga eseguita, Editora salva quello script se ha modifiche non salvate in una qualsiasi
scheda.

Una configurazione salvata non dipende da quale scheda è in primo piano: va bene qualsiasi file Java
aperto del progetto, e segnala un errore solo quando non ce n'è nessuno.
