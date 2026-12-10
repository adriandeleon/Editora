---
title: Kotlin
description: "Il language server Kotlin di JetBrains, l'esecuzione di file e script Kotlin, i test Kotlin e il debug di Kotlin."
source: 7e017d9531c0
---

Kotlin riceve l'intelligenza del codice dal Kotlin LSP di JetBrains, esegue dal margine file `.kt` e script `.kts`, e fa il debug con il debugger Java.

![ShelfTest.kt nell'editor con i segni di esecuzione nel margine accanto alla classe di test e a ogni metodo di test, e la finestra strumenti Struttura che elenca i test con i loro nomi tra backtick](/screenshots/docs/lang-kotlin.png "Una classe di test JUnit 5 in Kotlin: ogni test ha il proprio segno di esecuzione.")

## Language server

Il server Kotlin è il Kotlin LSP di JetBrains. Installalo dalla sua scheda in Impostazioni → LSP,
dal banner su un file `.kt`, oppure con **Installa: Language server…**; Editora dice
quanto è grande il download e aspetta la tua risposta. L'installatore imposta il
comando del server al launcher scaricato. Lasciato vuoto, il comando è
`kotlin-lsp --stdio`, il nome che gli dà il `kotlin-lsp` di Homebrew. Un comando che
imposti tu stesso viene mantenuto, quindi lì funziona ancora il `kotlin-language-server` di fwcd.

Il server importa la build Gradle o Maven del progetto, quindi la sua radice è la
cartella con `settings.gradle.kts` (o `settings.gradle`), altrimenti il
`build.gradle.kts`, `build.gradle` o `pom.xml` più vicino: tutti i moduli di una build
multi-modulo condividono un server. In una cartella che non hai reso attendibile, il server aspetta
finché non la rendi attendibile, perché l'importazione esegue la build (vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).
Una volta terminata l'importazione (pochi secondi per un progetto
piccolo, di più la prima volta che Gradle scarica i suoi plugin) segnala
errori e avvisi del compilatore e offre completamento, hover, vai alla definizione,
riferimenti, rinomina, lo schema, la formattazione e le azioni di codice.

Il server è in fase alfa. Controlla i file `.kt` nelle cartelle dei sorgenti della build;
uno script `.kts`, `build.gradle.kts` e un file `.kt` fuori da una build
non ricevono da esso né diagnostica né hover. Una cartella senza file di build non viene
importata affatto.

## Esecuzione

<a id="running-kotlin-files"></a>Kotlin gira con il compilatore Kotlin, `kotlinc`, sul JDK scelto nelle Impostazioni
per build ed esecuzioni (quello che usano Maven, Gradle e Java). Editora trova
`kotlinc` tramite `KOTLIN_HOME`, poi il tuo `PATH`, poi SDKMAN (`sdk install kotlin`). Quando nessuno di questi lo ha, Esegui dice che Kotlin non è installato invece di
avviare qualcosa. Viene usato solo `kotlinc`: anche il comando della nuova toolchain Kotlin
di JetBrains si chiama `kotlin` e non è il compilatore.

- Uno **script** (`.kts`, `.main.kts`) gira con `kotlinc -script`, dall'inizio.
- Un **programma** (un file `.kt` con una `fun main` di primo livello) viene prima compilato,
  insieme alla libreria standard di Kotlin, in un jar che Editora tiene
  nella sua cartella di configurazione, e poi gira con `java -jar`. La compilazione compare nella
  finestra Esegui, e Arresta la termina. Eseguire di nuovo il file senza modificarlo
  salta la compilazione; dopo una modifica il file viene compilato di nuovo e il vecchio jar
  viene eliminato. Il file viene compilato da solo, quindi un file `.kt` che usa altri
  file di un progetto Gradle gira invece tramite lo strumento di build.

Uno script di build Gradle (`build.gradle.kts`, `settings.gradle.kts`) non riceve ▶. Un
programma Kotlin in una [cartella remota](/docs/remote) non viene compilato da qui;
uno script Kotlin lì gira sul suo host.

## Test

In un progetto Maven o Gradle, un file di test Kotlin riceve un ▶ nel margine su ogni
test e sulla sua classe, e **Esegui il test al cursore** (`test.runAtCaret`) esegue il
test in cui si trova il cursore, o l'intera classe quando il cursore è tra un test e l'altro:

- Test **JUnit**: una funzione marcata `@Test` (o `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), anche con un nome tra backtick
  come ``fun `adds a book`()``.
- Spec **Kotest**: una classe che estende `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` o `AnnotationSpec`. Uno spec Kotest gira
  per intero: i suoi test sono stringhe, non funzioni, quindi un singolo test non viene eseguito
  da solo (le funzioni `@Test` di un `AnnotationSpec` sì).

Esegui il test al cursore ed Esegui il debug del test al cursore richiedono un progetto Maven o Gradle, come
le icone ▶ del margine. Il test gira tramite il task di test della build (il
`-Dtest=` di Maven, il `--tests` di Gradle), e i suoi risultati riempiono
[Risultati dei test](/docs/test-runner). **Esegui il debug del test al cursore**
(`test.debugAtCaret`) avvia la JVM di test sospesa e vi collega il debugger,
come per un [test Java](/docs/test-runner).

## Debug

Il debug di Kotlin si fa con un debugger integrato in Editora, quindi non c'è nulla da
installare oltre al compilatore Kotlin. Debug su un file Kotlin lo esegue come
[fa Esegui](#running), compilando prima un programma, e Debug su una configurazione
di esecuzione Kotlin usa il file, gli argomenti, la cartella, l'ambiente,
il JDK e gli argomenti della JVM di quella configurazione.

- I **breakpoint** funzionano in programmi, script e lambda, che il
  file stia o no in una cartella con il nome del suo package.
- I **frame** hanno il nome che dà loro Kotlin: `Hello.main` per una funzione di primo livello
  in `Hello.kt`, e `Hello.main { lambda }` per una lambda al suo interno.
- L'**esecuzione passo passo** va da una riga all'altra del tuo codice e scavalca la libreria standard
  di Kotlin e il meccanismo delle coroutine.
- Le **Variabili** mostrano le variabili locali del frame, `this`, e i campi di qualsiasi oggetto o
  gli elementi di un array. **Hover ed espressioni di controllo** leggono una variabile o un
  percorso di campi; non chiamano mai un metodo.
- **Eccezioni**: un'eccezione che esce dal tuo codice senza essere intercettata si ferma dove viene
  lanciata, attivo per impostazione predefinita; **Fermati sulle eccezioni intercettate** si ferma anche sulle
  eccezioni che il tuo codice intercetta.

Per un progetto Gradle, apri un file Kotlin e usa
[Debug tramite strumento di build](/docs/java#debug-via-the-build-tool): Gradle avvia l'app sotto
una JVM sospesa e il debugger Kotlin di Editora vi si collega, così i breakpoint nei
file `.kt` si agganciano. **Debug: Collega a un programma in esecuzione…** (`debug.attach`) da un file Kotlin si collega allo stesso
modo a qualsiasi JVM in ascolto per un debugger.

Non ancora supportati: condizioni, conteggi di passaggi e messaggi di log su un breakpoint (un
breakpoint del genere appare vuoto e lo dice), la valutazione di espressioni o chiamate di metodo,
l'hot code replace, e il debug su un host remoto o in un container.
