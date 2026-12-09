---
title: Esecuzione dei test
description: "Esegui e fai il debug dei test dal margine o dalla finestra Risultati dei test, con risultati in tempo reale, riesecuzione dei test falliti e framework Java, Python, JavaScript, Go, Rust e altri."
source: 4c66ff6da0f9
---

Parte di [Strumenti di build](/docs/build-tools).

Eseguire l'attività **test** di uno strumento di build, dall'albero delle attività, dalla palette
(`test.run`) o da un'icona nel margine, viene intercettato e mostrato in una finestra strumenti dedicata,
**Risultati dei test** (`M-g e` nella mappa Emacs), invece che solo come testo grezzo della console. Lo stesso
singolo processo viene comunque eseguito, e il suo output grezzo continua ad arrivare nella console Output.

La finestra mostra un'intestazione di stato con i conteggi di superati / falliti / saltati, una barra di avanzamento
e il tempo trascorso, sopra un albero di suite e test. Selezionare un test mostra il suo
messaggio di errore, lo stack trace e l'output catturato nel pannello dei dettagli, con
**frame dello stack cliccabili**. Doppio clic o `Enter` su un test porta al suo
sorgente. Il clic destro su una riga di test offre **Vai al test**, **Riesegui questo test**
e **Debug di questo test**; su una riga di classe, **Vai alla classe di test**, **Riesegui questa
classe** e **Debug di questa classe**. La voce Debug compare dove il debugger
Java è disponibile. Le stesse righe si eseguono da tastiera sul test selezionato:
`test.goToSelected`, `test.rerunSelected` e `test.debugSelected`. I
pulsanti di filtro sono `test.togglePassed`, `test.toggleFailed` e
`test.toggleSkipped`, `test.toggleFollow` tiene in vista il risultato più recente, e
`test.findInOutput` cerca nell'output del test selezionato. L'output, il messaggio di errore e lo stack trace di un test sono
conservati fino a 200.000 caratteri; oltre quel limite vengono mostrati l'inizio e la fine, con
una riga in mezzo che dice quanto è stato tralasciato.

I risultati vengono letti per strumento: Maven e Gradle leggono i report JUnit XML man mano che
vengono scritti (viene letto anche un `<reportsDirectory>` di Surefire o Failsafe del pom stesso, o
del suo padre), Go usa `go test -json`, npm legge TAP quando il
reporter lo emette, e Cargo analizza l'output di libtest. Per `node --test`, Risultati dei test legge anche
l'output predefinito di node:test, quindi `"test": "node --test"` riempie l'albero senza alcun
flag del reporter. Nell'output TAP un blocco `describe` è un gruppo, non un test fallito,
e un errore mostra il suo messaggio e lo stack.

Un file di test che *Esegui file* o *Esegui il test al cursore* esegue con il proprio runner
riempie anche Risultati dei test, mentre la console Esecuzione mostra il consueto report del runner:

| Runner | Come lo legge Risultati dei test |
| --- | --- |
| Jest | `--json --outputFile`, al termine dell'esecuzione |
| Vitest | il suo reporter `json` accanto a quello predefinito, al termine dell'esecuzione |
| Deno | `deno test --junit-path`, al termine dell'esecuzione |
| RSpec | `--format json --out` accanto al formato di console indicato dal tuo `.rspec` (altrimenti `progress`), al termine dell'esecuzione |
| Minitest, `bin/rails test` | la console dettagliata (`-v`), test per test |
| PHPUnit | `--log-junit`, al termine dell'esecuzione |
| ExUnit | `mix test --trace`, test per test |
| `dart test`, `flutter test` | `--file-reporter json:`, al termine dell'esecuzione |
| GoogleTest | `--gtest_output=xml:`, al termine dell'esecuzione |
| Catch2 | il suo reporter XML accanto a quello della console (Catch2 2: solo il reporter XML), al termine dell'esecuzione |
| doctest | il suo reporter XML, al termine dell'esecuzione (la console dice poco) |

Una riga apre il suo test dove è fallito, altrimenti dove è dichiarato. **Riesegui
i test falliti** e **Riesegui questo test** restringono l'esecuzione del file con il filtro del
runner stesso: `-t` per Jest e Vitest, `--filter` per Deno e PHPUnit, `--example`
per RSpec, `-n` per Minitest, `--only test:` per ExUnit, `--name` per Dart,
`--gtest_filter` per GoogleTest, una specifica di test per Catch2 e `--test-case` per
doctest. Un programma di test C o C++ viene ricompilato prima
([C & C++](/docs/c-cpp#tests)).
*Esegui file* su un file di test Dart esegue `dart test` (`flutter test` in un
pacchetto Flutter). I test di sbt, Mill e Scala CLI non vengono ancora
letti: il loro output resta nella console Output. Dove non è disponibile un formato strutturato, la
finestra lo dice e rimanda alla console Output.

Per un'esecuzione JVM senza filtri, Editora analizza in anticipo i sorgenti di test del progetto e
**precompila in grigio l'intero elenco previsto**, facendo diventare ogni voce verde o
rossa man mano che arrivano i risultati, così un'esecuzione lunga si legge come una barra di avanzamento invece che come classi
che compaiono già finite. I test parametrizzati e dinamici sono esclusi da questo
elenco iniziale, perché i loro id vengono generati durante l'esecuzione.

![La finestra strumenti Risultati dei test dopo un'esecuzione Maven: 9 test superati su 9 con una barra tutta verde e 2,0 s, un campo filtro, l'albero dei metodi di ShelfTest, ciascuno spuntato con il suo tempo, e il riepilogo dell'esecuzione a destra: 9 superati, 0 falliti, 0 saltati](/screenshots/docs/test-results.png "Risultati dei test dopo un'esecuzione dei test Maven: i conteggi nell'intestazione, ogni test nell'albero.")

Un test che Surefire ha rieseguito (`rerunFailingTestsCount`) mostra i suoi tentativi: un
test superato a un nuovo tentativo è contrassegnato **instabile ×n**, uno fallito a ogni tentativo
**ritentato ×n**, e il pannello dei dettagli contiene la traccia di ogni tentativo. Un filtro che
non corrisponde a nulla, come un `-Dtest=` digitato a mano in *Esegui personalizzato…*, mostra
*Nessun test corrisponde al filtro — non è stato eseguito nulla* invece di una build fallita.

Le classi e i metodi di test JUnit ricevono anche un'**icona di esecuzione nel margine** (con un
suggerimento che indica cosa esegue), e il menu contestuale di un file di test offre **Esegui
i test** per l'intera classe. `test.runAtCaret` e `test.runClassAtCaret` fanno lo
stesso da tastiera (`test.debugClassAtCaret` esegue il debug della classe), e `test.rerun`, `test.rerunFailed` e `test.stop`
controllano l'esecuzione. Queste icone JUnit nel margine richiedono un progetto Maven o Gradle
rilevato. Le ricevono anche i file di test Kotlin e Groovy: un test JUnit in Kotlin può
avere un nome tra backtick (``fun `adds a book`()``), i metodi di funzionalità di una specifica Spock
(`def "adds a book"()`) sono test, e una spec Kotest (`StringSpec`,
`FunSpec`, `DescribeSpec` e gli altri stili di spec) viene eseguita come classe intera (vedi
[test Kotlin](/docs/kotlin#tests) e [test Groovy](/docs/groovy#tests)).
I file di test Python ricevono le proprie, una per test (vedi
[Test Python](#python-tests)). Un file di test JavaScript o TypeScript ha un solo ▶ per
l'intero file, che lo esegue con Jest, Vitest, Deno o `node --test` (vedi
[test JavaScript e TypeScript](/docs/javascript-typescript#tests)); i suoi
risultati si possono rieseguire un test alla volta o solo quelli falliti.

**Esegui il test al cursore** (`test.runAtCaret`) esegue anche un singolo test negli altri file
di test di cui Editora fa il debug al cursore, senza il debugger: esegue il file come
fa *Esegui file*, ristretto al test in cui si trova il cursore (l'intero file quando il
cursore non è in nessun test). Si tratta di un test Go (`-test.run`), un `#[test]` Rust (il suo percorso,
esatto), un `test` o `group` Dart (`dart test --plain-name`), un test `node:test`
(`--test-name-pattern`, in Risultati dei test), un test Deno, un test Jest o Vitest,
un esempio RSpec (`rspec file:line`), un test Minitest
(`bin/rails test file:line` in un'app Rails, altrimenti `-n`), un test PHPUnit (`--filter`), un test
ExUnit (`mix test file:line`) e un test C# (`dotnet test --filter`). Il suo output
va dove va quello di *Esegui file*: la console Esecuzione, e Risultati dei test per tutti
questi runner tranne Go, Rust e C#.

I test nelle **classi annidate** hanno le proprie icone: un metodo dentro una classe JUnit
`@Nested`, o dentro una classe di test annidata statica, riceve un ▶, e così pure
la classe annidata stessa. Esegui e Debug indicano la classe annidata come
`Outer$Inner`, quindi vengono eseguiti solo i test di quella classe. Una classe i cui test sono tutti in
classi annidate è contrassegnata allo stesso modo.

**Esegui il debug del test al cursore** (`test.debugAtCaret`) e il menu contestuale dei risultati dei test
avviano il metodo o la classe JUnit selezionati tramite Maven o Gradle con la JVM
sospesa, poi collegano automaticamente il debugger Java di Editora. Serve lo
stesso adattatore di debug Java del normale debug Java. Con Maven, Editora sceglie una
porta di loopback libera prima dell'avvio, la passa in `-Dmaven.surefire.debug`,
e si collega non appena la JVM forkata è in ascolto su di essa, perché Surefire 3 stampa
il banner JDWP "Listening for transport" solo dopo che il test è stato eseguito. Mentre
attende, l'intestazione di Risultati dei test mostra *Debug: in attesa che la JVM di test apra la
porta N…*, e **Debug: Interrompi** (`debug.stop`) termina l'esecuzione Maven prima che esista una sessione. Dopo
60 s senza nessuno in ascolto lo stato lo segnala e rimanda alla finestra Output. Un
ulteriore fork della stessa esecuzione (più fork, riesecuzioni) viene collegato dopo che il
primo è terminato; il debug dei fork avviene uno alla volta. La JVM di test stampa una
riga "Debugger failed to attach: handshake failed" nella console Output: è
il controllo della porta di Editora, non un errore. Gradle mantiene il proprio banner. In un file di test JavaScript o TypeScript,
Esegui il debug del test al cursore esegue il debug del test al cursore con il suo runner (vedi
[Debug di JavaScript e TypeScript](/docs/javascript-typescript#debugging)). In un file di test Go esegue il debug della
funzione di test al cursore con Delve, e in una funzione `#[test]` Rust di quel solo
test con CodeLLDB (vedi [Debug di Go](/docs/go#debugging) e
[Debug di Rust](/docs/rust#debugging)).

## Testcontainers

I test JUnit che usano [Testcontainers](https://testcontainers.com) non richiedono nulla
a Editora oltre a ciò che richiede qualsiasi test Maven o Gradle: lo strumento di build li esegue,
Testcontainers avvia i loro container, e Risultati dei test, il ▶ nel margine ed
Esegui ed Esegui il debug del test al cursore funzionano come per qualsiasi altro test. Ciò che serve loro
è un motore di container che Testcontainers possa raggiungere: Docker, oppure Podman con il suo socket
API attivo (`systemctl --user enable --now podman.socket` su Linux).

La JVM di test riceve l'ambiente di Editora, con aggiunto il `PATH` della tua shell di login,
ma non le altre variabili impostate dai file di avvio della shell. Avviato da un
terminale, Editora passa `DOCKER_HOST` e le altre variabili `TESTCONTAINERS_`.
Avviato dal desktop, non le ha, quindi un socket Podman impostato solo
in `DOCKER_HOST` non viene trovato. Metti invece il socket in `~/.testcontainers.properties`,
che Testcontainers legge comunque sia stata avviata la JVM:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Usa il tuo id utente al posto di `1000` (`id -u`). Docker Desktop, e il socket di Docker
stesso su Linux, non richiedono impostazioni.

La prima esecuzione scarica ogni immagine, il che può richiedere un po' di tempo. Testcontainers registra
lo scaricamento e l'avvio del container tramite SLF4J, quindi un `slf4j-simple` con scope di test
li mostra nella console Output, mentre Risultati dei test attende il primo
risultato. Contrassegna la classe con `@Testcontainers(disabledWithoutDocker = true)` perché
venga saltata, invece di fallire, su una macchina senza un motore in esecuzione.

![Risultati dei test dopo un'esecuzione Maven di ShelfTest, i cui test usano PostgreSQL in un container: 1 test fallito su 7, 5 superati, 1 fallito e 1 saltato. Il test fallito è selezionato, e il pannello dei dettagli mostra la sua asserzione, atteso 0.00 ma era 0. L'editor sopra mostra la classe @Testcontainers e il suo campo PostgreSQLContainer.](/screenshots/docs/test-results-testcontainers.png "Una classe di test Testcontainers in Risultati dei test: il container parte una volta, poi si riempie il risultato di ogni test.")

`samples/tests/testcontainers/` nell'albero dei sorgenti è un progetto Maven i cui test
girano su PostgreSQL in questo modo.

## Test Python

I test Python non richiedono uno strumento di build. Un file di test (`test_*.py` o `*_test.py`) riceve
un ▶ su ogni test che pytest raccoglierebbe: ogni funzione `test`, ogni classe chiamata
`Test…` o derivata da `unittest.TestCase`, e ciascuno dei suoi metodi `test`.
La prima riga riceve un ▶ in più, **Esegui i test di questo file**. Esegui file
(`file.run`) su un file di test esegue i suoi test invece del file. Il menu
contestuale offre **Esegui questo test** o **Esegui i test**, ed **Esegui il test al cursore**
(`test.runAtCaret`) ed **Esegui la classe di test al cursore** (`test.runClassAtCaret`)
funzionano da tastiera. **Esegui i test** (`test.run`) esegue ogni test del
progetto quando un file Python è in primo piano, o quando non viene trovato alcuno strumento di build e la
radice del progetto contiene un `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` o `conftest.py`.

I test girano con lo stesso Python di Esegui (vedi
[script Python](/docs/python#running)), con la radice del progetto e la sua
cartella `src/` nel `PYTHONPATH`:

- **Con pytest** installato per quel Python, Editora esegue `python -m pytest`
  dalla radice del progetto (dalla cartella del file quando non c'è un progetto) e legge
  il suo report JUnit XML in Risultati dei test. Le posizioni degli errori come
  `tests/test_cart.py:14` sono cliccabili.
- **Senza pytest**, i test scritti con `unittest.TestCase` girano con il
  `python -m unittest` di Python stesso, dalla cartella del file di test (un'esecuzione dell'intero progetto
  dalla cartella `tests` del progetto, altrimenti dalla sua radice), e la riga di stato lo
  segnala. I loro risultati riempiono Risultati dei test man mano che vengono stampati.
- **Altrimenti** la riga di stato indica il Python e come installarvi pytest,
  per esempio `.venv/bin/python -m pip install pytest`.

L'output del comando arriva nella console **Esecuzione**, che inizia con la
riga di comando; Arresta lì o in Risultati dei test ferma i test. **Riesegui i test
falliti** (`test.rerunFailed`) esegue solo i test falliti, e
**Riesegui questo test**, **Vai al test** e **Riesegui i test** (`test.rerun`) funzionano come
per JUnit; anche **Ripeti ultima** nella finestra Esecuzione ripete l'esecuzione dei test.
**Debug di questo test** ed Esegui il debug del test al cursore sono descritti in
[Debug](/docs/debugging). Con l'esecuzione dei test disattivata, i test Python
girano comunque, solo nella console Esecuzione.

Attiva o disattiva l'intera funzione in **Impostazioni → Strumenti di build**
(`view.toggleTestRunner`). È disattivata in [modalità UI semplice](/docs/workspace).

## Copertura del codice

Editora mostra la copertura misurata dai tuoi strumenti: legge i report che
scrivono, ed **Esegui i test con copertura** può far sì che ne scrivano uno. Ogni file coperto da un report
riceve una sottile striscia nel margine, prima delle barre delle modifiche Git:

- **verde**: i test hanno eseguito la riga;
- **ambra**: la riga è stata eseguita, ma alcuni dei suoi rami mai;
- **rosso**: i test non hanno mai eseguito la riga.

Passa il mouse su una striscia per vedere cosa significa. La barra di stato mostra la quota di
righe coperte del file, come **Copertura 82%**. Il suo suggerimento dà i conteggi, e
fare clic su di essa porta alla successiva riga rossa o ambra
(**Copertura: Vai alla prossima riga non coperta**, `coverage.nextUncoveredLine`,
ricominciando dall'inizio).

Editora cerca i report nella cartella del progetto, e in ogni cartella direttamente
sotto di essa (un modulo Maven, un sottoprogetto Gradle, un pacchetto di un monorepo), dove
gli strumenti comuni li scrivono per impostazione predefinita:

| Formato | Scritto da | Cercato in |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart e Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), il reporter cobertura di Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven e Gradle con JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Profilo di copertura Go | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Più report vengono combinati: una riga conta come eseguita se un qualsiasi report dice che
è stata eseguita. I percorsi relativi di un report appartengono alla cartella per cui è stato scritto (il
modulo o pacchetto il cui `coverage/` o `target/` lo contiene): un percorso LCOV è il file di quella
cartella, e un percorso JaCoCo, Cobertura o Go corrisponde solo ai file sotto quella
cartella. Così i `src/index.ts` di due pacchetti mantengono ciascuno la propria copertura. Un profilo Go
indica i file per percorso di importazione, ed Editora associa quei percorsi ai file usando il
modulo in `go.mod`.

I report vengono cercati di nuovo quando termina un'esecuzione di test, quando la finestra torna
in primo piano, quando cambi scheda (al massimo ogni pochi secondi), e con
**Copertura: Ricarica** (`coverage.reload`), che dice anche cosa ha trovato. Un
report che non è cambiato non viene riletto. In un progetto su un altro computer (tramite
SSH) la ricerca avviene una volta all'apertura; dopo, solo quando termina un'esecuzione di test e
con **Copertura: Ricarica**, perché lì ogni ricerca è un viaggio di andata e ritorno per ogni posizione. Una ricerca
legge al massimo 256 MB di report, ciascuno fino a 128 MB. Le strisce si spostano con le righe che
inserisci o elimini, e restano su quelle righe quando salvi. Una riga digitata dopo
il report non ha striscia. Quando salvi un file più recente del report, le sue
strisce sbiadiscono finché i test non vengono eseguiti di nuovo.

### Esegui i test con copertura

**Esegui i test con copertura** (`test.runWithCoverage`, in **Esegui → Build**) esegue i
test del progetto tramite il suo strumento di build misurando la copertura, senza richiedere
modifiche al progetto. I risultati riempiono Risultati dei test come al solito, e il margine
mostra la copertura al termine dell'esecuzione, anche quando Risultati dei test è disattivato o occupato con
un'altra esecuzione.

| Strumento di build | Come | Report |
|---|---|---|
| Maven | JaCoCo indicato per esteso attorno a `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 o successivo) | JaCoCo applicato da uno script di init che Editora scrive nella sua cartella di configurazione, per ogni progetto con il plugin Java | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, che Jest accetta | `coverage/lcov.info` |

- **Maven con test falliti** scrive comunque il report: l'esecuzione prosegue fino a
  `jacoco:report` dopo un test fallito. Risultati dei test mostra gli errori, letti
  dai report di Surefire, anche se Maven stesso termina con BUILD SUCCESS.
- **Vitest** scrive LCOV solo quando la sua configurazione lo richiede:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Altri strumenti** non ci riescono senza modifiche al progetto, e il comando lo dice.
  Per Cargo, `cargo llvm-cov --lcov --output-path lcov.info` scrive un report
  che Editora legge.
- **Python:** esegui pytest con pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle su un host remoto** non è disponibile, perché lo script di init è su questa
  macchina.
- **Copertura disattivata:** il comando ti chiede prima di attivarla.

Disattiva la copertura in **Impostazioni → Strumenti di build → Mostra la copertura del codice**, oppure con
**Copertura: Attiva/disattiva copertura** (`coverage.toggle`). La copertura richiede un
progetto aperto, e un report salvato altrove non viene trovato.
