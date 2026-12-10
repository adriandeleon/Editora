---
title: Clojure
description: "clojure-lsp, l'esecuzione di file Clojure con la Clojure CLI, Leiningen o Babashka, e il debug di Clojure."
source: bbd802d6db58
---

Clojure riceve l'intelligenza del codice da `clojure-lsp`, esegue i file con la Clojure CLI, Leiningen o Babashka, e fa il debug con il debugger Java.

![src/shelf/core.clj nell'editor con un segno di esecuzione sulla forma ns, e la finestra strumenti Struttura che elenca il namespace shelf.core, items, checkout e parse-quantity con i loro vettori di argomenti](/screenshots/docs/lang-clojure.png "Un namespace Clojure e il suo schema nella finestra strumenti Struttura.")

## Language server

Il server Clojure è clojure-lsp. Editora usa il `clojure-lsp` del tuo `PATH`,
oppure installa una propria copia dalla scheda del server in Impostazioni → LSP, dal banner su un
file Clojure, oppure con **Installa: Language server…**. L'installazione è la build nativa
per la tua piattaforma (Linux e macOS su x64 e arm64, Windows su x64), fissata a
una release e verificata con il suo SHA-256.

Serve i file `.clj`, `.cljs`, `.cljc` e `.edn` con la diagnostica di clj-kondo,
completamento, hover, vai alla definizione, riferimenti, rinomina, azioni di codice, lo
schema e la formattazione. Per risolvere le dipendenze del progetto chiede allo
strumento del progetto stesso il classpath (`clojure -Spath`, `lein classpath`,
`bb print-deps` o `npx shadow-cljs classpath`), che trova nello stesso
`PATH` che Editora dà a ogni language server. Senza quello strumento funziona comunque sui
file del progetto stesso. In una cartella che non hai reso attendibile, un `project.clj`,
`build.boot`, `shadow-cljs.edn` o `.lsp/config.edn` fa aspettare il server finché non la rendi attendibile
(vedi [Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).

Gira un server per ogni radice di progetto: la cartella con un `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` o `build.boot`, altrimenti il repository. Ognuno di quei
file nella radice di un progetto fa anche sì che [Doctor](/docs/doctor)
si aspetti il server Clojure.

## Esecuzione

<a id="running-clojure-files"></a>Un file Clojure gira con uno di tre strumenti, scelto in base al file e al suo
progetto, la cartella più vicina sopra di esso con un `deps.edn`, `project.clj` o
`bb.edn`:

| Il file | Gira come |
| --- | --- |
| un namespace con `-main` in un progetto `deps.edn` | `clojure -M -m my-app.core`, nella cartella del progetto |
| un namespace con `-main` in un progetto `project.clj` | `lein run -m my-app.core`, nella cartella del progetto |
| un namespace con `-main` in nessun progetto | `clojure -M -m hello`, con la cartella del file nel classpath |
| qualsiasi altro file `.clj` o `.cljc` | uno script: `clojure -M <file>` (oppure `lein run -m clojure.main <file>`) |
| un file `.bb`, uno script `#!/usr/bin/env bb`, o qualsiasi file di un progetto con solo un `bb.edn` | `bb <file>` |

Un namespace gira tramite `-m` solo quando il suo nome corrisponde al suo percorso, come
`my-app.core` in `src/my_app/core.clj`, così lo strumento può trovarlo nel
classpath. Un namespace fuori da `src` vi viene aggiunto per l'esecuzione. Un progetto con
sia un `deps.edn` sia un `project.clj` gira con la Clojure CLI.

Un'esecuzione in una cartella di progetto carica il file del progetto stesso, che può eseguire codice
proprio: Leiningen valuta `project.clj` e i suoi plugin, un alias di `deps.edn`
può aggiungere opzioni della JVM come un `-javaagent`, e Babashka legge `bb.edn`. Quindi
Esegui e Debug su un file di un progetto del genere ti chiedono prima di
[rendere attendibile la cartella](/docs/trusted-folders), come fa la
[finestra delle attività](/docs/build-tools#clojure) dello strumento; rifiutare non esegue nulla, e
Riesegui chiede di nuovo se nel frattempo hai revocato l'attendibilità. Un file in nessun progetto viene eseguito
senza chiedere.

La Clojure CLI e Leiningen girano sul JDK scelto nelle Impostazioni per build ed
esecuzioni. Da Clojure 1.10.1 la CLI scrive lo stack trace di un'eccezione non intercettata
in un file temporaneo e stampa solo un riepilogo; Esegui imposta
`clojure.main.report=stderr`, così il rapporto completo è nella console di esecuzione e i suoi
frame sono link.

Editora trova `clojure`, `lein` e `bb` nel tuo `PATH`. Quando quello che serve a un file
manca, Esegui lo dice invece di avviare qualcosa. Su Windows la
Clojure CLI si usa meglio sotto WSL; vedi
[Eseguire in un container o in WSL](/docs/run-debug#running-in-a-container-or-wsl).

Il comando `clojure` del pacchetto `clojure` di Debian e Ubuntu (e di
Fedora) non è la Clojure CLI: avvia solo `clojure.main`, senza `-M`,
senza librerie `deps.edn` e senza alias. Dove quello è il `clojure` del tuo
`PATH`, Esegui e Debug avviano invece il file su `java` con il jar di Clojure di quel pacchetto
e `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
e la barra di stato lo dice. Un progetto `deps.edn` che elenca librerie non può
girare in quel modo, ed Esegui dice cosa installare. Doctor segnala un `clojure` del genere sotto
Strumenti di build. Per avere la vera CLI, segui
[Install Clojure](https://clojure.org/guides/install_clojure).

## Test

I test Clojure girano dalla [finestra della Clojure CLI, di Leiningen o di
Babashka](/docs/build-tools#clojure), come l'alias `-M:test` o `lein test`.
Il loro output resta nella console Output, perché la finestra
[Risultati dei test](/docs/test-runner) non legge l'output dei test runner
Clojure, e un file di test Clojure non ha un ▶ per ogni test.

## Debug

Il debug di Clojure si fa con lo stesso debugger integrato di Groovy, senza nulla da
installare. Debug su un file Clojure lo esegue come [fa Esegui](#running), sotto
la Clojure CLI o Leiningen, e Debug su una configurazione di esecuzione di uno script Clojure
usa il file, gli argomenti, la cartella, l'ambiente, il JDK e gli argomenti della JVM
di quella configurazione.

- I **breakpoint** funzionano nelle funzioni di un namespace e nelle forme di primo livello
  di uno script. Clojure compila `src/my_app/core.clj` in classi che indicano
  `core.clj` come loro sorgente, ed è così che un breakpoint le trova.
- L'**esecuzione passo passo** va da una riga all'altra del tuo codice e scavalca il runtime
  di Clojure e `clojure.core`.
- I **frame** hanno il nome che Clojure dà alla funzione, come
  `my-app.core/greet` (non la classe `my_app.core$greet`).
- Le **Variabili** mostrano le variabili locali di un frame, tenute in vita per l'intera funzione durante
  una sessione (`clojure.compiler.disable-locals-clearing`), così una variabile locale si legge ancora
  dopo il suo ultimo uso. Un valore appare come la sua classe, come `PersistentVector`;
  espandilo per vederne i campi. Nel programma non viene chiamato nulla per stamparlo.
- **Eccezioni**: un'eccezione che esce dal tuo codice senza essere intercettata si ferma dove è stata
  lanciata, attivo per impostazione predefinita come per Groovy.

Il debug degli script Babashka non è possibile: `bb` è un programma nativo, senza una JVM a cui
il debugger possa collegarsi. Debug lo dice e non esegue nulla; esegui lo script, oppure
fai il debug dello stesso codice sotto la Clojure CLI.

Il debugger vede le classi in cui i tuoi file sono stati compilati quando il programma
le ha caricate. Una funzione che ridefinisci da un REPL viene compilata di nuovo in una nuova
classe, quindi un breakpoint impostato prima della ridefinizione non si ferma in essa, e
il codice valutato in un REPL non ha un file in cui fermarsi. Le condizioni dei breakpoint e i
messaggi di log, la valutazione di espressioni e il debug su un host remoto non sono
ancora supportati, come per Groovy.
