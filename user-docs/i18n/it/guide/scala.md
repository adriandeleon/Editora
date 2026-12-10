---
title: Scala
description: "Metals, l'esecuzione di programmi e script Scala e il debug di Scala."
source: 07d72af1515b
---

Scala riceve l'intelligenza del codice da Metals, esegue dal margine programmi e script `.sc`, e fa il debug tramite Metals.

![Shelf.test.scala nell'editor, una suite munit i cui test verificano lo scaffale, e la finestra strumenti Struttura che elenca la ShelfSuite e le chiamate Shelf, Pricing e Restock dentro i suoi test](/screenshots/docs/lang-scala.png "Una suite munit in Scala e il suo schema nella finestra strumenti Struttura.")

## Language server

Il server Scala è [Metals](https://scalameta.org/metals/) 1.6.9. Installalo
dalla sua scheda in Impostazioni → LSP, dal banner su un file `.scala`, oppure con **Installa:
Language server…**. Non ha alcun comando finché non è installato: l'installatore
lo imposta a `java` con le opzioni JVM di Metals e i jar scaricati, ed Editora
lo esegue con il JDK scelto per Maven, Gradle ed Esegui, non con il primo `java`
del tuo `PATH`.

Metals lavora sulla build che trova nella radice dell'area di lavoro: una build sbt
(`build.sbt`), una build Mill (`build.mill`, o un `build.sc` di Mill 0.x), un progetto Scala
CLI (`project.scala`), una build già esportata tramite BSP (`.bsp/`), oppure una
build Gradle o Maven. La prima volta che ne vede una chiede se **importare
la build**; la domanda compare come finestra di dialogo, e l'editor resta utilizzabile mentre
è aperta. La domanda con pulsanti di qualsiasi server riceve la stessa finestra di dialogo. Un'importazione esegue lo strumento di build e compila il progetto, il che richiede
un minuto o più la prima volta. Metals mostra il suo avanzamento nella barra di stato.
In una cartella che non hai reso attendibile, Metals aspetta finché non la rendi attendibile (vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).

Segnala gli errori del compilatore, e offre completamento, hover, vai alla definizione,
riferimenti, rinomina, lo schema e la formattazione (con un `.scalafmt.conf`). Quando
Metals chiede un valore o una scelta propria, si apre un campo di testo o un selettore.

Un `build.sbt`, `build.mill`, `build.sc` o `project.scala` nella radice di un progetto
fa sì che [Doctor](/docs/doctor) si aspetti Metals.

## Esecuzione

<a id="running-scala-files"></a>Il modo in cui gira un file Scala dipende dalla build a cui appartiene:

- Un file di una build **sbt** (con un `build.sbt` sopra di esso) esegue la sua classe principale
  tramite sbt, nella console sbt della [finestra Output](/docs/build-tools):
  `sbt "runMain demo.hello"` con i tuoi argomenti, dalla radice della build (la
  cartella più in alto con un `build.sbt`).
- Un file di una build **Mill** gira tramite Mill allo stesso modo:
  `./mill app.runMain demo.hello`, dove `app` è il modulo la cui cartella `src`
  contiene il file. Viene usato il launcher `./mill` del progetto quando ne ha uno.
- Un file di una build **Gradle** o **Maven** si esegue dalla finestra strumenti di quella
  build; Esegui lo dice invece di eseguire il file da solo.
- Qualsiasi altro file, e uno script `.sc`, gira con **Scala CLI**:
  `scala-cli run Main.scala -- args`. In un progetto Scala CLI (una cartella con
  `project.scala`), gira l'intera cartella, con la classe principale del file. Scala
  CLI legge le direttive `//> using` per le dipendenze e la versione di Scala.

sbt e Mill compilano ed eseguono il codice Scala della build stessa (`build.sbt` e
`project/`, `build.mill` o `build.sc`), e Scala CLI, quando riceve una cartella di progetto,
esegue le macro e i plugin del compilatore di ogni sorgente lì presente. Quindi la prima esecuzione in
una cartella che non hai reso attendibile ti chiede di
[rendere attendibile la cartella](/docs/trusted-folders), come fanno gli
[strumenti di build](/docs/build-tools), e lo stesso fa Debug; rifiutare non esegue nulla.
Un file che Scala CLI esegue da solo viene eseguito senza chiedere.

Scala CLI gira sul JDK scelto nelle Impostazioni per build ed esecuzioni, che Editora
passa come `JAVA_HOME`. Editora lo trova come `scala-cli` nel tuo `PATH`, poi
`scala` (il comando `scala` è Scala CLI da Scala 3.5), poi gli
`scalacli` e `scala` di SDKMAN. Quando non ce n'è nessuno, Esegui dice che Scala CLI non è installato
invece di avviare qualcosa. La prima esecuzione di una versione di Scala scarica il suo
compilatore, quindi richiede più tempo.

## Test

I test Scala girano con il task di test della build stessa dalla sua
[finestra delle attività](/docs/build-tools): `test` in sbt, `__.test` in Mill, `test` in
Scala CLI. Il loro output resta nella console Output, perché la finestra
[Risultati dei test](/docs/test-runner) non lo legge ancora, e un
file di test Scala non ha un ▶ per ogni test.

## Debug

Il debug di un file di una build sbt, Mill, Gradle o Maven lo fa
[Metals](#language-server), che ha importato la build: Debug chiede a Metals di
compilare il build target del file e di avviare il suo adattatore di debug, che esegue il
programma con il classpath della build. Metals deve essere installato, in esecuzione per il
file, e aver finito di importare la build; altrimenti Debug lo dice. La prima sessione
aspetta la compilazione.

Il debug di uno script `.sc`, di un file fuori da qualsiasi build e di un progetto Scala CLI si fa
con un debugger integrato in Editora, quindi non c'è nulla da installare: il programma
gira con Scala CLI come lo esegue Esegui, con l'agente del debugger passato come
`--java-opt`. I breakpoint si agganciano per nome del file, perché il package di un file Scala non
deve per forza corrispondere alla sua cartella. L'esecuzione passo passo salta la libreria standard
(`scala.runtime`, le collezioni, `Predef`). Il frame di una lambda si legge
`Main { lambda }`, quello di una definizione di primo livello `Main.greet`, e i metodi
di un object `Util.twice`. Variabili locali, `this` e campi vengono mostrati senza eseguire alcun
codice nel programma. I breakpoint condizionali e i logpoint non sono ancora supportati
lì.
