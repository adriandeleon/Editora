---
title: Groovy
description: "Il language server Groovy, l'esecuzione di script Groovy, i test Groovy e Spock e il debug di Groovy."
source: 82061bb00516
---

Groovy riceve l'intelligenza del codice da `gls`, esegue dal margine script e classi, e fa il debug con il debugger Java.

![shelf.groovy nell'editor con un segno di esecuzione alla riga 1, l'elenco degli articoli, e la finestra strumenti Struttura che elenca i metodi checkout e parseQuantity con i loro tipi di ritorno](/screenshots/docs/lang-groovy.png "Uno script Groovy e il suo schema nella finestra strumenti Struttura.")

## Language server

Il server Groovy è `gls`, del progetto gvy. Installalo dalla sua scheda in Impostazioni → LSP, dal banner
su un file `.groovy`, oppure con **Installa: Language server…**. Non ha alcun comando finché
non è installato. L'installatore imposta il suo comando a `java -jar` con il
jar scaricato, ed Editora lo esegue con il JDK scelto per Maven, Gradle ed
Esegui, non con il primo `java` del tuo `PATH`.

Segnala gli errori del compilatore Groovy, e offre completamento, hover, vai alla
definizione, riferimenti, rinomina, lo schema e la formattazione. Le regole di stile
di CodeNarc sono disattivate: segnalano quasi ogni riga del normale Groovy.

All'avvio, il server risolve le dipendenze di una build Gradle o Maven,
il che esegue la build. In una cartella che non hai reso attendibile, una build lì presente lo fa
aspettare finché non rendi attendibile la cartella (vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build));
uno script sciolto o un `Jenkinsfile` senza build accanto si avvia come al solito.

Un `Jenkinsfile` nella radice di un progetto fa sì che [Doctor](/docs/doctor)
si aspetti il server Groovy, come fa un file `.groovy` aperto. Un `build.gradle` da solo
no, perché la maggior parte dei progetti Gradle con uno script di build Groovy sono progetti
Java.

## Esecuzione

<a id="running-groovy-scripts"></a>Un file Groovy gira con `groovy` sul JDK scelto nelle Impostazioni per build ed
esecuzioni (quello che usano Maven, Gradle e Java), che Editora passa come
`JAVA_HOME`. Editora trova `groovy` tramite `GROOVY_HOME`, poi il tuo `PATH`,
poi SDKMAN. Quando nessuno di questi lo ha, Esegui dice che Groovy non è installato invece
di avviare qualcosa. Anche uno script di build Gradle (`build.gradle`) e un
`Jenkinsfile` sono Groovy, ma non ricevono ▶: nessuno li esegue come
programma.

## Test

In un progetto Maven o Gradle, un file di test Groovy riceve un ▶ nel margine su ogni
test e sulla sua classe, e **Esegui il test al cursore** (`test.runAtCaret`) esegue il
test in cui si trova il cursore, o l'intera classe quando il cursore è tra un test e l'altro:

- Test **JUnit**: un metodo `void` o `def` marcato `@Test` (o
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- Specifiche **Spock**: una classe che estende `Specification`. Ogni feature
  method, come `def "adds a book"()`, è un test, senza annotazione.

Esegui il test al cursore ed Esegui il debug del test al cursore richiedono un progetto Maven o Gradle, come
le icone ▶ del margine. Il test gira tramite il task di test della build (il
`-Dtest=` di Maven, il `--tests` di Gradle), e i suoi risultati riempiono
[Risultati dei test](/docs/test-runner). **Esegui il debug del test al cursore**
(`test.debugAtCaret`) avvia la JVM di test sospesa e vi collega il debugger,
come per un [test Java](/docs/test-runner).

## Debug

Il debug di Groovy si fa con un debugger integrato in Editora, quindi non c'è nulla da
installare. Debug su un file Groovy lo esegue come [fa Esegui](#running), e
Debug su una configurazione di esecuzione di uno script Groovy usa lo script, gli
argomenti, la cartella, l'ambiente, il JDK e gli argomenti della JVM di quella configurazione.

- I **breakpoint** funzionano in script, classi e closure.
- L'**esecuzione passo passo** va da una riga all'altra del tuo codice e scavalca il runtime
  di Groovy stesso, che si trova tra quasi ogni coppia di chiamate che uno script fa.
- Le **Variabili** mostrano le variabili locali del frame, `this`, e i campi di qualsiasi oggetto o
  gli elementi di un array. Il frame di una closure prende il nome del metodo in cui
  si trova, come `Report.run { closure }`.
- **Hover ed espressioni di controllo** leggono una variabile o un percorso di campi come `order.total`.
  Non chiamano mai un metodo, quindi guardare non può cambiare il programma.
- **Eccezioni**: un'eccezione che esce dal tuo codice senza essere intercettata si ferma dove è stata
  lanciata. È attivo per impostazione predefinita per Groovy; **Fermati sulle eccezioni intercettate** si ferma anche
  sulle eccezioni che il tuo codice intercetta. Le eccezioni che Groovy lancia e intercetta dentro
  il suo runtime non si fermano mai.

Non ancora supportati: condizioni, conteggi di passaggi e messaggi di log su un breakpoint (un
breakpoint del genere appare vuoto e lo dice), la valutazione di espressioni o chiamate di metodo,
l'hot code replace, e il debug su un host remoto o in un container.
